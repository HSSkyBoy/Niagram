package com.android.billingclient.api;

public final class PendingPurchasesParams {
    public static final class Builder {
        public Builder enableOneTimeProducts() {
            return this;
        }

        public Builder enablePrepaidPlans() {
            return this;
        }

        public PendingPurchasesParams build() {
            return new PendingPurchasesParams();
        }
    }

    public static Builder newBuilder() {
        return new Builder();
    }
}
