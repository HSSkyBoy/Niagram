package com.android.billingclient.api;

public final class ConsumeParams {
    public static final class Builder {
        public Builder setPurchaseToken(String purchaseToken) {
            return this;
        }

        public ConsumeParams build() {
            return new ConsumeParams();
        }
    }

    public static Builder newBuilder() {
        return new Builder();
    }
}
