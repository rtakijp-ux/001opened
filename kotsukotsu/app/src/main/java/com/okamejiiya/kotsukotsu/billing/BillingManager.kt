package com.okamejiiya.kotsukotsu.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.okamejiiya.kotsukotsu.data.HabitRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * P7: Google Play Billing. Offers a one-time purchase and monthly/yearly subscriptions, acknowledges purchases,
 * and restores Premium from Google Play ("購入を復元", also checked silently on every app start).
 * There is no server; the purchase state is verified with Google Play on the device.
 */
class BillingManager(context: Context) : PurchasesUpdatedListener {

    data class Offer(
        val productId: String,
        val basePlanId: String?,
        val label: String,
        val price: String,
        val details: ProductDetails,
        val offerToken: String?,
    )

    private val _offers = MutableStateFlow<List<Offer>>(emptyList())
    val offers: StateFlow<List<Offer>> = _offers.asStateFlow()

    /** A message for the Premium screen (null = nothing to say). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private fun withConnection(onFail: (BillingResult) -> Unit = {}, block: () -> Unit) {
        if (client.isReady) {
            block(); return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) block() else onFail(result)
            }

            override fun onBillingServiceDisconnected() {
                // Reconnected lazily by the next call.
            }
        })
    }

    /** Loads prices and silently re-checks purchases. */
    fun refresh() {
        withConnection(onFail = { Log.i(TAG, "billing unavailable: ${it.debugMessage}") }) {
            loadOffers()
            checkPurchases(userInitiated = false)
        }
    }

    /** "購入を復元": asks Google Play for this account's purchases. */
    fun restore() {
        _busy.value = true
        _message.value = null
        withConnection(onFail = {
            _busy.value = false
            _message.value = "Google Play に接続できませんでした。ネットワークと Play ストアのログインを確認してください"
        }) { checkPurchases(userInitiated = true) }
    }

    fun launch(activity: Activity, offer: Offer) {
        _message.value = null
        withConnection(onFail = { _message.value = "Google Play に接続できませんでした" }) {
            val params = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details)
            offer.offerToken?.let { params.setOfferToken(it) }
            val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params.build())).build()
            val result = client.launchBillingFlow(activity, flow)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                _message.value = "購入画面を開けませんでした（${result.responseCode}）"
            }
        }
    }

    private fun loadOffers() {
        val list = mutableListOf<Offer>()
        var pendingQueries = 2
        fun done() {
            pendingQueries--
            if (pendingQueries == 0) {
                _offers.value = list.sortedBy { PremiumCatalog.planOrder(it.productId, it.basePlanId) }
            }
        }
        query(PremiumCatalog.LIFETIME, BillingClient.ProductType.INAPP) { details ->
            for (d in details) {
                val price = d.oneTimePurchaseOfferDetails?.formattedPrice ?: continue
                synchronized(list) { list += Offer(d.productId, null, PremiumCatalog.planLabel(d.productId, null), price, d, null) }
            }
            done()
        }
        query(PremiumCatalog.SUBSCRIPTION, BillingClient.ProductType.SUBS) { details ->
            for (d in details) {
                for (o in d.subscriptionOfferDetails.orEmpty()) {
                    // Use each base plan's plain offer (no introductory offer id) for a clear price.
                    if (o.offerId != null) continue
                    val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: continue
                    synchronized(list) {
                        list += Offer(
                            d.productId, o.basePlanId, PremiumCatalog.planLabel(d.productId, o.basePlanId),
                            phase.formattedPrice, d, o.offerToken,
                        )
                    }
                }
            }
            done()
        }
    }

    private fun query(productId: String, type: String, onResult: (List<ProductDetails>) -> Unit) {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(productId).setProductType(type).build()),
        ).build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) onResult(queryResult.productDetailsList)
            else onResult(emptyList())
        }
    }

    private fun checkPurchases(userInitiated: Boolean) {
        val all = mutableListOf<Purchase>()
        var remaining = 2
        var failed = false
        fun finish() {
            remaining--
            if (remaining > 0) return
            _busy.value = false
            if (failed) {
                if (userInitiated) _message.value = "購入情報を確認できませんでした。時間をおいてもう一度お試しください"
                return
            }
            handle(all, userInitiated)
        }
        for (type in listOf(BillingClient.ProductType.INAPP, BillingClient.ProductType.SUBS)) {
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { result, purchases ->
                synchronized(all) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) all += purchases else failed = true
                    finish()
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.let { acknowledgeAll(it) }
                // Re-query both types so a new purchase never hides an existing one.
                checkPurchases(userInitiated = false)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> _message.value = null
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
            else -> _message.value = "購入できませんでした（${result.responseCode}）"
        }
    }

    private fun handle(purchases: List<Purchase>, userInitiated: Boolean) {
        acknowledgeAll(purchases)
        val infos = purchases.map {
            PremiumCatalog.PurchaseInfo(
                it.products,
                it.purchaseState == Purchase.PurchaseState.PURCHASED,
                it.purchaseState == Purchase.PurchaseState.PENDING,
            )
        }
        val entitled = PremiumCatalog.isEntitled(infos)
        HabitRepository.setPremium(entitled)
        _message.value = when {
            entitled && userInitiated -> "プレミアムを復元しました。ありがとうございます！"
            entitled -> null
            PremiumCatalog.hasPending(infos) -> "お支払いの完了を待っています。完了するとプレミアムになります"
            userInitiated -> "このGoogleアカウントでの購入は見つかりませんでした"
            else -> null
        }
    }

    private fun acknowledgeAll(purchases: List<Purchase>) {
        for (p in purchases) {
            if (p.purchaseState != Purchase.PurchaseState.PURCHASED || p.isAcknowledged) continue
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
            client.acknowledgePurchase(params) { r ->
                if (r.responseCode != BillingClient.BillingResponseCode.OK) Log.w(TAG, "acknowledge failed: ${r.debugMessage}")
            }
        }
    }

    companion object {
        private const val TAG = "Billing"
    }
}
