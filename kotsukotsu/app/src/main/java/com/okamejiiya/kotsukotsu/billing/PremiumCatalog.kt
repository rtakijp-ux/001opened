package com.okamejiiya.kotsukotsu.billing

/**
 * Product ids to create in Play Console (Monetize > Products):
 * - In-app product  "premium_lifetime" (買い切り)
 * - Subscription    "premium" with base plans "monthly" and "yearly"
 */
object PremiumCatalog {
    const val LIFETIME = "premium_lifetime"
    const val SUBSCRIPTION = "premium"
    const val PLAN_MONTHLY = "monthly"
    const val PLAN_YEARLY = "yearly"

    val ALL_PRODUCTS = setOf(LIFETIME, SUBSCRIPTION)

    /** Minimal view of a purchase, so the entitlement rule can be unit-tested without Play. */
    data class PurchaseInfo(val products: List<String>, val purchased: Boolean, val pending: Boolean)

    fun isEntitled(purchases: List<PurchaseInfo>): Boolean =
        purchases.any { p -> p.purchased && p.products.any { it in ALL_PRODUCTS } }

    fun hasPending(purchases: List<PurchaseInfo>): Boolean =
        purchases.any { p -> p.pending && p.products.any { it in ALL_PRODUCTS } }

    /** Display order and label for a plan. */
    fun planLabel(productId: String, basePlanId: String?): String = when {
        productId == LIFETIME -> "買い切り"
        basePlanId == PLAN_YEARLY -> "年額"
        basePlanId == PLAN_MONTHLY -> "月額"
        else -> "定期購入"
    }

    fun planOrder(productId: String, basePlanId: String?): Int = when {
        basePlanId == PLAN_MONTHLY -> 0
        basePlanId == PLAN_YEARLY -> 1
        productId == LIFETIME -> 2
        else -> 3
    }
}
