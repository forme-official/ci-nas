package com.formeofficial.ciunas.core

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Sells one emergency unblock at a time through Google Play.
 *
 * The Play Store app on the phone takes the payment. Ciúnas has no internet
 * access itself, and never sees who paid or how.
 */
class UnblockShop(context: Context, private val onChange: (Outcome) -> Unit) {
    enum class Outcome {
        BOUGHT,
        /** Waiting for approval, such as by a parent or a slow payment. Added when it clears. */
        WAITING,
        CANCELLED,
        FAILED,
    }

    private val store = Store(context)
    private val main = Handler(Looper.getMainLooper())
    private var product: ProductDetails? = null

    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases -> main.post { purchased(result, purchases.orEmpty()) } }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    /**
     * Gives the price in the buyer's own currency, or null if Google Play can't
     * be reached. Also picks up anything already paid for but not added yet.
     */
    fun load(then: (price: String?) -> Unit) = connect { ready ->
        if (!ready) return@connect then(null)
        pickUp {
            val wanted = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT).setProductType(ProductType.INAPP).build()
            client.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(listOf(wanted)).build()
            ) { _, found ->
                main.post {
                    product = found.productDetailsList.firstOrNull()
                    then(offer()?.formattedPrice)
                }
            }
        }
    }

    /** Shows Google Play's own payment sheet. The answer comes through [onChange]. */
    fun buy(activity: Activity) {
        val details = product
        val offer = offer()
        if (details == null || offer == null) return onChange(Outcome.FAILED)
        store.purchaseOpen = true
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
        offer.offerToken?.let { item.setOfferToken(it) }
        val result = client.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build(),
        )
        if (result.responseCode != BillingResponseCode.OK) onChange(Outcome.FAILED)
    }

    /** Adds purchases that finished while Ciúnas was closed. */
    fun settle() {
        if (store.purchaseOpen) connect { ready -> if (ready) pickUp {} }
    }

    fun close() = client.endConnection()

    private fun offer() = product?.oneTimePurchaseOfferDetailsList?.firstOrNull()

    private fun purchased(result: BillingResult, purchases: List<Purchase>) {
        when (result.responseCode) {
            BillingResponseCode.OK -> {
                purchases.forEach(::receive)
                onChange(
                    if (purchases.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }) Outcome.BOUGHT
                    else Outcome.WAITING
                )
            }
            BillingResponseCode.USER_CANCELED -> {
                store.purchaseOpen = false
                onChange(Outcome.CANCELLED)
            }
            // Paid earlier but not added yet.
            BillingResponseCode.ITEM_ALREADY_OWNED -> pickUp {
                onChange(if (store.bought.left > 0) Outcome.BOUGHT else Outcome.WAITING)
            }
            // Left open, in case the payment did go through. The next check settles it.
            else -> onChange(Outcome.FAILED)
        }
    }

    private fun pickUp(then: () -> Unit) {
        val kind = QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()
        client.queryPurchasesAsync(kind) { result, purchases ->
            main.post {
                if (result.responseCode == BillingResponseCode.OK) {
                    purchases.forEach(::receive)
                    // Nothing left waiting for approval.
                    if (purchases.isEmpty()) store.purchaseOpen = false
                }
                then()
            }
        }
    }

    /** Adds a purchase once, and only then tells Google Play it was delivered. */
    private fun receive(purchase: Purchase) {
        if (PRODUCT !in purchase.products || purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        store.bought = store.bought.add(purchase.purchaseToken, purchase.quantity)
        val done = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.consumeAsync(done) { result, _ ->
            if (result.responseCode == BillingResponseCode.OK) store.purchaseOpen = false
        }
    }

    private fun connect(then: (Boolean) -> Unit) {
        if (client.isReady) return then(true)
        var answered = false
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                main.post {
                    if (!answered) {
                        answered = true
                        then(result.responseCode == BillingResponseCode.OK)
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                // Connected again the next time it is needed.
            }
        })
    }

    companion object {
        /** Must match the one-time product in Google Play Console. The price is set there, not here. */
        const val PRODUCT = "ciunas.unblock.one"
    }
}
