// Adapted from Foqos (AppBlockerUtil.swift), MIT License, Copyright (c) 2024 Ali Waseem.

import FamilyControls
import ManagedSettings

/// Switches the block on and off. Used by the app and by the monitor extension,
/// which share the same named store.
///
/// The block lives in a ManagedSettingsStore, which iOS keeps enforcing even
/// when Ciúnas is closed. We ask the store itself whether blocking is on, so
/// the app can never disagree with what the phone is actually doing.
struct Blocker {
  private let store = ManagedSettingsStore(named: ManagedSettingsStore.Name("ciunas"))

  var isBlocking: Bool {
    let shield = store.shield
    return shield.applications != nil
      || shield.applicationCategories != nil
      || shield.webDomains != nil
  }

  func start(selection: FamilyActivitySelection, stopAppDeletion: Bool) {
    let apps = selection.applicationTokens
    let categories = selection.categoryTokens
    let sites = selection.webDomainTokens

    store.shield.applications = apps.isEmpty ? nil : apps
    store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories)
    store.shield.webDomains = sites.isEmpty ? nil : sites
    store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories)

    // While this is on, iOS will not let any app be deleted.
    store.application.denyAppRemoval = stopAppDeletion
  }

  /// Lifts the shield for a break, but keeps "stop app deleting" on,
  /// so Ciúnas cannot be deleted during the break to escape the block.
  func pause() {
    store.shield.applications = nil
    store.shield.applicationCategories = nil
    store.shield.webDomains = nil
    store.shield.webDomainCategories = nil
  }

  func stop() {
    store.clearAllSettings()
  }
}
