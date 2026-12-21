package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.parser.ParserRegistry
import com.even.tracker.domain.parser.RawNotificationInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParserRegistryTest {

    private val registry = ParserRegistry()
    private val now = 1_766_300_000_000L

    @Test
    fun gpay_debitPaidTo_parsesAmountMerchantAndRef() {
        val result = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_GPAY,
                notificationKey = "gpay-1",
                title = "You paid ₹1,200.50 to Zomato",
                body = "UPI Ref No 412345678901",
                postedAt = now,
            )
        )
        assertNotNull(result)
        assertEquals(TransactionDirection.DEBIT, result!!.direction)
        assertEquals(120_050L, result.amountPaise)
        assertEquals("Zomato", result.merchantRaw)
        assertEquals("zomato", result.merchantNorm)
        assertEquals("412345678901", result.refId)
    }

    @Test
    fun gpay_creditPaidYou_parsesCorrectly() {
        val result = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_GPAY,
                notificationKey = "gpay-2",
                title = "Rahul Sharma paid you ₹500",
                body = "Credited to your bank account",
                postedAt = now,
            )
        )
        assertNotNull(result)
        assertEquals(TransactionDirection.CREDIT, result!!.direction)
        assertEquals(50_000L, result.amountPaise)
        assertEquals("Rahul Sharma", result.merchantRaw)
        assertEquals("rahul sharma", result.merchantNorm)
    }

    @Test
    fun phonepe_debitAndCredit_parseCleanly() {
        val debit = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_PHONEPE,
                notificationKey = "pp-1",
                title = "Payment successful",
                body = "Paid Rs. 20 to Sharma Chai Wala successfully. UTR: 998877665544",
                postedAt = now,
            )
        )
        assertNotNull(debit)
        assertEquals(TransactionDirection.DEBIT, debit!!.direction)
        assertEquals(2_000L, debit.amountPaise)
        assertEquals("Sharma Chai Wala", debit.merchantRaw)
        assertEquals("998877665544", debit.refId)

        val credit = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_PHONEPE,
                notificationKey = "pp-2",
                title = "Money received",
                body = "Received ₹1,500 from Aman Verma in your bank account",
                postedAt = now,
            )
        )
        assertNotNull(credit)
        assertEquals(TransactionDirection.CREDIT, credit!!.direction)
        assertEquals(150_000L, credit.amountPaise)
        assertEquals("Aman Verma", credit.merchantRaw)
    }

    @Test
    fun paytm_missingMerchant_fallsBackToUnknown() {
        val debit = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_PAYTM,
                notificationKey = "pt-1",
                title = "Paid ₹40",
                body = "Sent ₹40 via Paytm UPI",
                postedAt = now,
            )
        )
        assertNotNull(debit)
        assertEquals(TransactionDirection.DEBIT, debit!!.direction)
        assertEquals(4_000L, debit.amountPaise)
        assertEquals("Unknown", debit.merchantRaw)
    }

    @Test
    fun bhim_debitWithEmoji_stripsEmojiAndParses() {
        val debit = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_BHIM,
                notificationKey = "bhim-1",
                title = "✅ Paid ₹299 to Netflix India",
                body = "Ref: BHIM12345678",
                postedAt = now,
            )
        )
        assertNotNull(debit)
        assertEquals(TransactionDirection.DEBIT, debit!!.direction)
        assertEquals(29_900L, debit.amountPaise)
        assertEquals("Netflix India", debit.merchantRaw)
        assertEquals("BHIM12345678", debit.refId)
    }

    @Test
    fun amazonPay_debitAndRefund_parseProperly() {
        val debit = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_AMAZON_PAY,
                notificationKey = "amz-1",
                title = "Amazon Pay",
                body = "Paid INR 349.50 at Swiggy using UPI",
                postedAt = now,
            )
        )
        assertNotNull(debit)
        assertEquals(TransactionDirection.DEBIT, debit!!.direction)
        assertEquals(34_950L, debit.amountPaise)
        assertEquals("Swiggy", debit.merchantRaw)

        val refund = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_AMAZON_PAY,
                notificationKey = "amz-2",
                title = "Refund processed",
                body = "Refund of ₹199 from Amazon in your wallet",
                postedAt = now,
            )
        )
        assertNotNull(refund)
        assertEquals(TransactionDirection.CREDIT, refund!!.direction)
        assertEquals(19_900L, refund.amountPaise)
        assertEquals("Amazon", refund.merchantRaw)
    }

    @Test
    fun smsAndChatApps_areStrictlyIgnoredInV1() {
        val sms = registry.parse(
            RawNotificationInput(
                sourcePkg = "com.google.android.apps.messaging",
                notificationKey = "sms-1",
                title = "HDFC Bank",
                body = "Rs.500 debited from A/c XX4821. Avl Bal Rs.5,432",
                postedAt = now,
            )
        )
        val whatsapp = registry.parse(
            RawNotificationInput(
                sourcePkg = "com.whatsapp",
                notificationKey = "wa-1",
                title = "Rahul",
                body = "You paid ₹400 to me yesterday?",
                postedAt = now,
            )
        )
        assertNull(sms)
        assertNull(whatsapp)
    }

    @Test
    fun promosRewardsAndFailedPayments_areIgnored() {
        val scratchCard = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_GPAY,
                notificationKey = "gpay-promo",
                title = "You won a reward!",
                body = "Scratch card unlocked. Paid ₹500 to get cashback offer",
                postedAt = now,
            )
        )
        val failed = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_PHONEPE,
                notificationKey = "pp-fail",
                title = "Payment failed",
                body = "Paid ₹250 to Uber failed. Amount will be refunded",
                postedAt = now,
            )
        )
        val collectRequest = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_PAYTM,
                notificationKey = "pt-req",
                title = "Collect request",
                body = "Rahul requested money ₹400 from you",
                postedAt = now,
            )
        )
        assertNull(scratchCard)
        assertNull(failed)
        assertNull(collectRequest)
    }

    @Test
    fun merchantWithPreposition_andRefundForFailedOrder_parseCleanly() {
        val chaiOnWheels = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_GPAY,
                notificationKey = "gpay-cow",
                title = "You paid ₹40 to Chai on Wheels",
                body = "UPI Ref No 512345678901",
                postedAt = now,
            )
        )
        assertNotNull(chaiOnWheels)
        assertEquals("Chai on Wheels", chaiOnWheels!!.merchantRaw)
        assertEquals(4_000L, chaiOnWheels.amountPaise)

        val refundFailed = registry.parse(
            RawNotificationInput(
                sourcePkg = ParserRegistry.PKG_AMAZON_PAY,
                notificationKey = "amz-refund-fail",
                title = "Refund processed",
                body = "Refund for failed order ₹199 from Swiggy",
                postedAt = now,
            )
        )
        assertNotNull(refundFailed)
        assertEquals(TransactionDirection.CREDIT, refundFailed!!.direction)
        assertEquals(19_900L, refundFailed.amountPaise)
        assertEquals("Swiggy", refundFailed.merchantRaw)
    }
}
