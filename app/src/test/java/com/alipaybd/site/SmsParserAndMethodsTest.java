package com.alipaybd.site;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;

import org.junit.Test;

public class SmsParserAndMethodsTest {

    @Test
    public void testBkashDetectionAndParsing() {
        PaymentMethods.MethodInfo info = PaymentMethods.detectFromSender("bkash");
        assertNotNull(info);
        assertEquals("bKash", info.label);

        SmsParser.ParsedSms parsed = SmsParser.parse(
                "You have received Tk 1,500.50 from 01712345678. Fee Tk 0.00. TrxID ABC123XYZ at 06/12/2026"
        );
        assertEquals("ABC123XYZ", parsed.trxId);
        assertEquals(1500.50, parsed.amount, 0.01);
        assertEquals("01712345678", parsed.phone);
    }

    @Test
    public void testCellfinVsIslamiBankDifferentiation() {
        PaymentMethods.MethodInfo cellfin = PaymentMethods.detectFromSender("Islami.Bank");
        assertNotNull(cellfin);
        assertEquals("Cellfin", cellfin.label);

        PaymentMethods.MethodInfo islamiBank = PaymentMethods.detectFromSender("IslamiBank");
        assertNotNull(islamiBank);
        assertEquals("Islami Bank", islamiBank.label);
    }

    @Test
    public void testPrefixNormalizationAndUnknownSender() {
        PaymentMethods.MethodInfo sureCash = PaymentMethods.detectFromSender("01717059542");
        assertNotNull(sureCash);
        assertEquals("Sure Cash", sureCash.label);

        PaymentMethods.MethodInfo sureCashAlt = PaymentMethods.detectFromSender("16495");
        assertNotNull(sureCashAlt);
        assertEquals("Sure Cash", sureCashAlt.label);

        assertNull(PaymentMethods.detectFromSender("GP-OFFER"));
    }

    @Test
    public void testSuffixAmountAndFormattedPhone() {
        SmsParser.ParsedSms parsed = SmsParser.parse(
                "Cash In 2,450.00 Tk from +8801812-345678 successful. TxnID is NAG998877"
        );
        assertEquals("NAG998877", parsed.trxId);
        assertEquals(2450.00, parsed.amount, 0.01);
        assertEquals("01812345678", parsed.phone);
    }
}
