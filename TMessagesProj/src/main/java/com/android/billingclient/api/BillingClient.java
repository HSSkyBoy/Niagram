package com.android.billingclient.api;

import android.content.Context;

public abstract class BillingClient {
    public @interface BillingResponseCode {
        int SERVICE_TIMEOUT = -3;
        int FEATURE_NOT_SUPPORTED = -2;
        int SERVICE_DISCONNECTED = -1;
        int OK = 0;
        int USER_CANCELED = 1;
        int SERVICE_UNAVAILABLE = 2;
        int BILLING_UNAVAILABLE = 3;
        int ITEM_UNAVAILABLE = 4;
        int DEVELOPER_ERROR = 5;
        int ERROR = 6;
        int ITEM_ALREADY_OWNED = 7;
        int ITEM_NOT_OWNED = 8;
        int NETWORK_ERROR = 12;
    }

    public @interface ProductType {
        String INAPP = "inapp";
        String SUBS = "subs";
    }

    public static final class Builder {
        Builder(Context context) {}

        public Builder enablePendingPurchases(PendingPurchasesParams pendingPurchasesParams) {
            return this;
        }

        public Builder setListener(PurchasesUpdatedListener listener) {
            return this;
        }

        public BillingClient build() {
            return null;
        }
    }

    public static Builder newBuilder(Context context) {
        return new Builder(context);
    }
}
