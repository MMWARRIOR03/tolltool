package com.example.tollTool.entity;

/**
 * Enumeration of supported payment methods
 */
public enum PaymentMethod {
    CREDIT_CARD("Credit Card", true, true, false),
    DEBIT_CARD("Debit Card", true, true, false),
    DIGITAL_WALLET("Digital Wallet", true, true, true),
    WALLET("Digital Wallet", true, true, true),
    BANK_TRANSFER("Bank Transfer", true, false, false),
    NET_BANKING("Net Banking", true, false, false),
    PREPAID_ACCOUNT("Prepaid Account", true, true, true),
    MOBILE_PAYMENT("Mobile Payment", true, true, true),
    UPI("UPI", true, true, true),
    FASTAG("FASTag", true, true, true),
    CASH("Cash", false, false, false);

    private final String displayName;
    private final boolean electronic;
    private final boolean supportsInstantProcessing;
    private final boolean mobileFriendly;

    PaymentMethod(String displayName, boolean electronic, boolean supportsInstantProcessing, boolean mobileFriendly) {
        this.displayName = displayName;
        this.electronic = electronic;
        this.supportsInstantProcessing = supportsInstantProcessing;
        this.mobileFriendly = mobileFriendly;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return displayName;
    }

    public boolean isElectronic() {
        return electronic;
    }

    public boolean supportsInstantProcessing() {
        return supportsInstantProcessing;
    }

    public boolean isMobileFriendly() {
        return mobileFriendly;
    }
}