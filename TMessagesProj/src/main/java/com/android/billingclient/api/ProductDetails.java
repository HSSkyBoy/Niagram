package com.android.billingclient.api;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

public final class ProductDetails {
    @NonNull
    public String getProductId() {
        return "";
    }

    @NonNull
    public String getProductType() {
        return "";
    }

    @NonNull
    public String getTitle() {
        return "";
    }

    @NonNull
    public String getName() {
        return "";
    }

    @NonNull
    public String getDescription() {
        return "";
    }

    @Nullable
    public OneTimePurchaseOfferDetails getOneTimePurchaseOfferDetails() {
        return null;
    }

    @Nullable
    public List<SubscriptionOfferDetails> getSubscriptionOfferDetails() {
        return Collections.emptyList();
    }

    public static final class OneTimePurchaseOfferDetails {
        public long getPriceAmountMicros() {
            return 0L;
        }

        @NonNull
        public String getFormattedPrice() {
            return "";
        }

        @NonNull
        public String getPriceCurrencyCode() {
            return "";
        }

        @NonNull
        public String getOfferToken() {
            return "";
        }

        @Nullable
        public String getOfferId() {
            return null;
        }
    }

    public static final class PricingPhase {
        public int getBillingCycleCount() {
            return 0;
        }

        public int getRecurrenceMode() {
            return 0;
        }

        public long getPriceAmountMicros() {
            return 0L;
        }

        @NonNull
        public String getBillingPeriod() {
            return "";
        }

        @NonNull
        public String getFormattedPrice() {
            return "";
        }

        @NonNull
        public String getPriceCurrencyCode() {
            return "";
        }
    }

    public static class PricingPhases {
        @NonNull
        public List<PricingPhase> getPricingPhaseList() {
            return Collections.emptyList();
        }
    }

    public static final class SubscriptionOfferDetails {
        @NonNull
        public PricingPhases getPricingPhases() {
            return new PricingPhases();
        }

        @NonNull
        public String getBasePlanId() {
            return "";
        }

        @Nullable
        public String getOfferId() {
            return null;
        }

        @NonNull
        public String getOfferToken() {
            return "";
        }

        @NonNull
        public List<String> getOfferTags() {
            return Collections.emptyList();
        }
    }
}
