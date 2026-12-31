"""Makes the signing files for one TestFlight upload, then removes them.

Run on the GitHub Mac by the "Send to TestFlight" workflow:
  python3 signing.py setup     makes a distribution certificate and App Store
                               profiles through the App Store Connect API, and
                               installs them for this run
  python3 signing.py cleanup   deletes the profiles and revokes the certificate

Each run uses a fresh Mac and throws its keys away, so nothing is kept between
runs. Revoking the certificate afterwards does not affect builds already sent
to TestFlight or the App Store.

Needs: ASC_KEY_ID, ASC_ISSUER_ID, KEY_PATH (the .p8 file) and RUNNER_TEMP.
"""

import base64
import json
import os
import pathlib
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

import jwt
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.hazmat.primitives.serialization.pkcs12 import PBES
from cryptography.x509.oid import NameOID

API = "https://api.appstoreconnect.apple.com/v1"

# Bundle ID → profile name. The names match project.yml (Release settings).
PROFILES = {
    "com.forme-official.ciunas": "Ciunas CI App",
    "com.forme-official.ciunas.shield": "Ciunas CI Shield",
    "com.forme-official.ciunas.monitor": "Ciunas CI Monitor",
    "com.forme-official.ciunas.widget": "Ciunas CI Widget",
}

TEMP = pathlib.Path(os.environ["RUNNER_TEMP"]) / "signing"
STATE = TEMP / "state.json"
KEYCHAIN = TEMP / "ci.keychain-db"


def token():
    key = pathlib.Path(os.environ["KEY_PATH"]).read_text()
    now = int(time.time())
    return jwt.encode(
        {"iss": os.environ["ASC_ISSUER_ID"], "iat": now, "exp": now + 900, "aud": "appstoreconnect-v1"},
        key,
        algorithm="ES256",
        headers={"kid": os.environ["ASC_KEY_ID"], "typ": "JWT"},
    )


def api(method, path, body=None, quiet=False):
    request = urllib.request.Request(
        path if path.startswith("http") else API + path,
        method=method,
        data=json.dumps(body).encode() if body is not None else None,
        headers={"Authorization": "Bearer " + token(), "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(request) as response:
            text = response.read().decode()
            return json.loads(text) if text else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode()
        sys.exit(f"{'' if quiet else '::error::'}App Store Connect said no to {method} {path}: {error.code} {detail}")


def run(*command, **kwargs):
    return subprocess.run(command, check=True, text=True, **kwargs)


def setup():
    TEMP.mkdir(parents=True, exist_ok=True)
    state = {"profiles": [], "certificate": None}

    # 1. A new key and certificate request, made on this Mac only.
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    csr = (
        x509.CertificateSigningRequestBuilder()
        .subject_name(x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Ciunas CI")]))
        .sign(key, hashes.SHA256())
    )
    csr_text = csr.public_bytes(serialization.Encoding.PEM).decode()

    # 2. Apple turns it into an Apple Distribution certificate.
    created = api("POST", "/certificates", {"data": {"type": "certificates", "attributes": {
        "certificateType": "DISTRIBUTION", "csrContent": csr_text}}})["data"]
    state["certificate"] = created["id"]
    STATE.write_text(json.dumps(state))
    certificate = x509.load_der_x509_certificate(base64.b64decode(created["attributes"]["certificateContent"]))
    print("Made a distribution certificate for this run.")

    # 3. Put key and certificate in a keychain that only this run uses.
    password = base64.b64encode(os.urandom(18)).decode()
    p12 = pkcs12.serialize_key_and_certificates(
        b"Ciunas CI", key, certificate, None,
        serialization.PrivateFormat.PKCS12.encryption_builder()
        .kdf_rounds(50000)
        .key_cert_algorithm(PBES.PBESv1SHA1And3KeyTripleDESCBC)
        .hmac_hash(hashes.SHA1())
        .build(password.encode()),
    )
    p12_path = TEMP / "dist.p12"
    p12_path.write_bytes(p12)
    run("security", "create-keychain", "-p", password, str(KEYCHAIN))
    run("security", "set-keychain-settings", "-lut", "21600", str(KEYCHAIN))
    run("security", "unlock-keychain", "-p", password, str(KEYCHAIN))
    run("security", "import", str(p12_path), "-k", str(KEYCHAIN), "-P", password,
        "-T", "/usr/bin/codesign", "-T", "/usr/bin/security")
    run("security", "set-key-partition-list", "-S", "apple-tool:,apple:,codesign:", "-s",
        "-k", password, str(KEYCHAIN), stdout=subprocess.DEVNULL)
    existing = run("security", "list-keychains", "-d", "user", capture_output=True).stdout.split()
    existing = [k.strip('"') for k in existing]
    run("security", "list-keychains", "-d", "user", "-s", str(KEYCHAIN), *existing)
    p12_path.unlink()

    # 4. One App Store profile per bundle ID, using this certificate.
    folders = [
        pathlib.Path.home() / "Library/MobileDevice/Provisioning Profiles",
        pathlib.Path.home() / "Library/Developer/Xcode/UserData/Provisioning Profiles",
    ]
    for folder in folders:
        folder.mkdir(parents=True, exist_ok=True)

    for identifier, name in PROFILES.items():
        found = api("GET", f"/bundleIds?filter[identifier]={identifier}&limit=200")["data"]
        matches = [b for b in found if b["attributes"]["identifier"] == identifier]
        if not matches:
            sys.exit(f"::error::Bundle ID {identifier} is not registered in Certificates, Identifiers & Profiles.")
        bundle_id = matches[0]["id"]

        # Shows what Apple has switched on for this bundle ID, to make
        # missing settings in Certificates, Identifiers & Profiles easy to spot.
        # Only for the log: never stops the run.
        try:
            capabilities = api("GET", f"/bundleIds/{bundle_id}/bundleIdCapabilities", quiet=True)["data"]
            names = sorted(c["attributes"].get("capabilityType", "?") for c in capabilities)
            print(f"{identifier} has: {', '.join(names) or 'nothing'}")
        except SystemExit as problem:
            print(f"Could not list what {identifier} has: {problem}")

        # A profile left over from a run that stopped early would clash by name.
        old = api("GET", f"/profiles?filter[name]={urllib.parse.quote(name)}&limit=200")["data"]
        for profile in old:
            if profile["attributes"]["name"] == name:
                api("DELETE", f"/profiles/{profile['id']}")

        profile = api("POST", "/profiles", {"data": {
            "type": "profiles",
            "attributes": {"name": name, "profileType": "IOS_APP_STORE"},
            "relationships": {
                "bundleId": {"data": {"type": "bundleIds", "id": bundle_id}},
                "certificates": {"data": [{"type": "certificates", "id": state["certificate"]}]},
            },
        }})["data"]
        state["profiles"].append(profile["id"])
        STATE.write_text(json.dumps(state))

        content = base64.b64decode(profile["attributes"]["profileContent"])
        uuid = profile["attributes"]["uuid"]
        for folder in folders:
            (folder / f"{uuid}.mobileprovision").write_bytes(content)
        print(f"Made profile '{name}' for {identifier}.")


def cleanup():
    if KEYCHAIN.exists():
        subprocess.run(["security", "delete-keychain", str(KEYCHAIN)])
    if not STATE.exists():
        print("Nothing to clean up.")
        return
    state = json.loads(STATE.read_text())
    for profile_id in state["profiles"]:
        api("DELETE", f"/profiles/{profile_id}")
    if state["certificate"]:
        api("DELETE", f"/certificates/{state['certificate']}")
    print("Deleted this run's profiles and revoked its certificate.")


if __name__ == "__main__":
    {"setup": setup, "cleanup": cleanup}[sys.argv[1]]()
