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

    @Test fun planLabels() {
        assertEquals("買い切り", PremiumCatalog.planLabel("premium_lifetime", null))
        assertEquals("月額", PremiumCatalog.planLabel("premium", "monthly"))
        assertEquals("年額", PremiumCatalog.planLabel("premium", "yearly"))
    }
}
