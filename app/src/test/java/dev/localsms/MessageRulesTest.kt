package dev.localsms

import org.junit.Assert.*
import org.junit.Test

class MessageRulesTest {
    @Test fun detectsContextualCodes() {
        assertEquals("123456", MessageRules.otp("Your OTP is 123456. Do not share."))
        assertEquals("0451", MessageRules.otp("0451 is your verification code."))
        assertEquals("98765432", MessageRules.otp("Use one-time password: 98765432"))
    }
    @Test fun avoidsUnrelatedNumbers() {
        assertNull(MessageRules.otp("Your balance is 123456 rupees."))
        assertNull(MessageRules.otp("Call 9876543210 for an OTP."))
        assertNull(MessageRules.otp("OTP: X123456Y"))
        assertNull(MessageRules.otp("OTP " + "x".repeat(60) + " 123456"))
    }
    @Test fun picksNearestCodeAndPreservesLeadingZeros() {
        assertEquals("001234", MessageRules.otp("Ref 78901. Your verification code is 001234"))
    }
    @Test fun categoriesAreDeterministic() {
        assertEquals(Category.CODES, MessageRules.category("Payment OTP 123456"))
        assertEquals(Category.TRANSACTIONS, MessageRules.category("Your account was credited"))
        assertEquals(Category.OFFERS, MessageRules.category("A sale is on now"))
        assertEquals(Category.PERSONAL, MessageRules.category("See you soon"))
    }
    @Test fun rejectsMultipleRecipientsAndAcceptsShortCodes() {
        assertTrue(MessageRules.validRecipient("+91 98765 43210"))
        assertTrue(MessageRules.validRecipient("12345"))
        assertFalse(MessageRules.validRecipient("1234;5678"))
        assertFalse(MessageRules.validRecipient("1234,5678"))
        assertFalse(MessageRules.validRecipient("BANK"))
        assertFalse(MessageRules.validRecipient(""))
    }
    @Test fun recentCodesHaveBoundedAge() {
        assertTrue(MessageRules.recent(700_000, 1_000_000))
        assertFalse(MessageRules.recent(699_999, 1_000_000))
        assertFalse(MessageRules.recent(1_000_001, 1_000_000))
    }
}
