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

    enum class Plan { LIFETIME, YEARLY, MONTHLY, OTHER }

    /** Which plan a product / base plan is (the UI turns it into a localized label). */
    fun plan(productId: String, basePlanId: String?): Plan = when {
        productId == LIFETIME -> Plan.LIFETIME
        basePlanId == PLAN_YEARLY -> Plan.YEARLY
        basePlanId == PLAN_MONTHLY -> Plan.MONTHLY
        else -> Plan.OTHER
    }

    fun planOrder(productId: String, basePlanId: String?): Int = when {
        basePlanId == PLAN_MONTHLY -> 0
        basePlanId == PLAN_YEARLY -> 1
        productId == LIFETIME -> 2
        else -> 3
    }
}
