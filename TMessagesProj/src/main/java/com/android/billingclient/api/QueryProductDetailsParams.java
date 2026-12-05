package com.android.billingclient.api;

import java.util.List;

public final class QueryProductDetailsParams {
    public static final class Builder {
        public Builder setProductList(List<Product> productList) {
            return this;
        }

        public QueryProductDetailsParams build() {
            return new QueryProductDetailsParams();
        }
    }

    public static final class Product {
        public static final class Builder {
            public Builder setProductId(String productId) {
                return this;
            }

            public Builder setProductType(String productType) {
                return this;
            }

            public Product build() {
                return new Product();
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
