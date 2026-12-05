package com.android.billingclient.api;

import java.util.List;

public class BillingFlowParams {
    public static final class Builder {
        public Builder setObfuscatedAccountId(String obfuscatedAccountId) {
            return this;
        }

        public Builder setObfuscatedProfileId(String obfuscatedProfileId) {
            return this;
        }

        public Builder setProductDetailsParamsList(List<ProductDetailsParams> productDetailsParamsList) {
            return this;
        }

        public Builder setSubscriptionUpdateParams(SubscriptionUpdateParams subscriptionUpdateParams) {
            return this;
        }

        public BillingFlowParams build() {
            return new BillingFlowParams();
        }
    }

    public static final class ProductDetailsParams {
        private final ProductDetails productDetails;

        private ProductDetailsParams(ProductDetails productDetails) {
            this.productDetails = productDetails;
        }

        public static final class Builder {
            private ProductDetails productDetails;

            public Builder setProductDetails(ProductDetails productDetails) {
                this.productDetails = productDetails;
                return this;
            }

            public Builder setOfferToken(String offerToken) {
                return this;
            }

            public ProductDetailsParams build() {
                return new ProductDetailsParams(productDetails);
            }
        }

        public static Builder newBuilder() {
            return new Builder();
        }

        public ProductDetails zza() {
            return productDetails;
        }
    }

    public static final class SubscriptionUpdateParams {
        public @interface ReplacementMode {
            int CHARGE_FULL_PRICE = 5;
        }

        public static final class Builder {
            public Builder setOldPurchaseToken(String purchaseToken) {
                return this;
            }

            public Builder setSubscriptionReplacementMode(int replacementMode) {
                return this;
            }

            public SubscriptionUpdateParams build() {
                return new SubscriptionUpdateParams();
            }
        }

        public static Builder newBuilder() {
            return new Builder();
        }
    }

    public static Builder newBuilder() {
        return new Builder();
    }
}
