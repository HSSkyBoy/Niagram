package com.android.billingclient.api;

public final class QueryPurchasesParams {
    public static final class Builder {
        public Builder setProductType(String productType) {
            return this;
        }

        public Builder includeSuspendedSubscriptions(boolean include) {
            return this;
        }

        public QueryPurchasesParams build() {
            return new QueryPurchasesParams();
        }
    }

    public static Builder newBuilder() {
        return new Builder();
    }
}
