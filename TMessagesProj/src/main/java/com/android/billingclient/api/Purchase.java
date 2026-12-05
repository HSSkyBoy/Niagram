package com.android.billingclient.api;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Purchase {
    public @interface PurchaseState {
        int UNSPECIFIED_STATE = 0;
        int PURCHASED = 1;
        int PENDING = 2;
    }

    public Purchase(@NonNull String jsonPurchaseInfo, @NonNull String signature) {
    }

    public int getPurchaseState() {
        return PurchaseState.UNSPECIFIED_STATE;
    }

    @NonNull
    public List<String> getProducts() {
        return Collections.emptyList();
    }

    @NonNull
    public ArrayList<String> getSkus() {
        return new ArrayList<>();
    }

    @Nullable
    public String getOrderId() {
        return null;
    }

    @NonNull
    public String getPurchaseToken() {
        return "";
    }

    @NonNull
    public String getOriginalJson() {
        return "";
    }

    @NonNull
    public String getSignature() {
        return "";
    }

    @NonNull
    public String getPackageName() {
        return "";
    }

    @NonNull
    public String getDeveloperPayload() {
        return "";
    }

    public long getPurchaseTime() {
        return 0L;
    }

    public int getQuantity() {
        return 0;
    }

    @Nullable
    public AccountIdentifiers getAccountIdentifiers() {
        return null;
    }

    public boolean isAcknowledged() {
        return false;
    }

    public boolean isAutoRenewing() {
        return false;
    }
}
