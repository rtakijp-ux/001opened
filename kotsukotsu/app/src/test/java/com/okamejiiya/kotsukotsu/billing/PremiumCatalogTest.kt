package com.okamejiiya.kotsukotsu.billing

import com.okamejiiya.kotsukotsu.billing.PremiumCatalog.PurchaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumCatalogTest {
    @Test fun entitlement() {
        assertTrue(PremiumCatalog.isEntitled(listOf(PurchaseInfo(listOf("premium_lifetime"), purchased = true, pending = false))))
        assertTrue(PremiumCatalog.isEntitled(listOf(PurchaseInfo(listOf("premium"), purchased = true, pending = false))))
        assertFalse(PremiumCatalog.isEntitled(listOf(PurchaseInfo(listOf("premium"), purchased = false, pending = true))))
        assertFalse(PremiumCatalog.isEntitled(listOf(PurchaseInfo(listOf("other"), purchased = true, pending = false))))
        assertTrue(PremiumCatalog.hasPending(listOf(PurchaseInfo(listOf("premium_lifetime"), purchased = false, pending = true))))
    }

    @Test fun plans() {
        assertEquals(PremiumCatalog.Plan.LIFETIME, PremiumCatalog.plan("premium_lifetime", null))
        assertEquals(PremiumCatalog.Plan.MONTHLY, PremiumCatalog.plan("premium", "monthly"))
        assertEquals(PremiumCatalog.Plan.YEARLY, PremiumCatalog.plan("premium", "yearly"))
        assertEquals(PremiumCatalog.Plan.OTHER, PremiumCatalog.plan("premium", "weekly"))
    }
}
