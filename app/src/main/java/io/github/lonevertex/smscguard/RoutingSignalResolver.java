package io.github.lonevertex.smscguard;

import android.app.Application;

/**
 * Android reflection adapter for subscription, slot, and carrier signals. It deliberately returns an
 * incomplete signal set on reflection failure; policy then preserves the original SMSC.
 */
final class RoutingSignalResolver {
    private static final int PRIMARY_SLOT_INDEX = 0;
    private static final int SECONDARY_SLOT_INDEX = 1;
    private static final long REFLECTION_LOG_THROTTLE_MS = 120_000L;
    private static final long ROUTING_CACHE_TTL_MS = 300_000L;
    private static final int ROUTING_CACHE_MAX_ENTRIES = 8;

    private final DiagnosticLogger logger;
    private final BoundedTtlCache<Integer, RoutingSignals> routingCache =
            new BoundedTtlCache<>(ROUTING_CACHE_MAX_ENTRIES, ROUTING_CACHE_TTL_MS);

    RoutingSignalResolver(DiagnosticLogger logger) {
        this.logger = logger;
    }

    RoutingSignals resolve(Object smsManager) {
        int subscriptionId = resolveSubscriptionId(smsManager);
        long now = System.currentTimeMillis();
        if (subscriptionId != RoutingSignals.INVALID_SUBSCRIPTION_ID) {
            RoutingSignals cached = routingCache.get(subscriptionId, now);
            if (cached != null) {
                return cached;
            }
        }

        int slotIndex = resolveSlotIndex(subscriptionId, smsManager);
        CarrierInfo carrierInfo = resolveCarrierInfo(subscriptionId);
        RoutingSignals resolved = new RoutingSignals(subscriptionId, slotIndex, carrierInfo.carrierName, carrierInfo.mccMnc);
        boolean hasCarrierSignals = !carrierInfo.carrierName.isEmpty() || !carrierInfo.mccMnc.isEmpty();
        if (subscriptionId != RoutingSignals.INVALID_SUBSCRIPTION_ID && hasCarrierSignals) {
            routingCache.put(subscriptionId, resolved, now);
        }
        return resolved;
    }

    private int resolveSubscriptionId(Object smsManager) {
        Integer fromSmsManager = tryReadIntMethod(smsManager, "getSubscriptionId");
        if (isValidSubscriptionId(fromSmsManager)) {
            return fromSmsManager;
        }
        Integer legacySubId = tryReadIntMethod(smsManager, "getSubId");
        if (isValidSubscriptionId(legacySubId)) {
            return legacySubId;
        }
        Integer fieldSubId = tryReadIntField(smsManager, "mSubId");
        return isValidSubscriptionId(fieldSubId)
                ? fieldSubId
                : RoutingSignals.INVALID_SUBSCRIPTION_ID;
    }

    private int resolveSlotIndex(int subscriptionId, Object smsManager) {
        if (subscriptionId != RoutingSignals.INVALID_SUBSCRIPTION_ID) {
            Integer slotFromSubscriptionManager = resolveSlotFromSubscriptionManager(subscriptionId);
            if (isValidSlot(slotFromSubscriptionManager)) {
                return slotFromSubscriptionManager;
            }
        }
        Integer slotFromSmsManager = tryReadIntMethod(smsManager, "getSlotIndex");
        if (isValidSlot(slotFromSmsManager)) {
            return slotFromSmsManager;
        }
        Integer slotFromSimSlot = tryReadIntMethod(smsManager, "getSimSlotIndex");
        if (isValidSlot(slotFromSimSlot)) {
            return slotFromSimSlot;
        }
        Integer slotField = tryReadIntField(smsManager, "mSlotIndex");
        return isValidSlot(slotField) ? slotField : RoutingSignals.INVALID_SLOT_INDEX;
    }

    private Integer resolveSlotFromSubscriptionManager(int subscriptionId) {
        Integer viaGetSlotIndex = callSubscriptionSlotMethod("getSlotIndex", subscriptionId);
        if (isValidSlot(viaGetSlotIndex)) {
            return viaGetSlotIndex;
        }
        Integer viaGetPhoneId = callSubscriptionSlotMethod("getPhoneId", subscriptionId);
        if (isValidSlot(viaGetPhoneId)) {
            return viaGetPhoneId;
        }
        Integer viaGetSlotId = callSubscriptionSlotMethod("getSlotId", subscriptionId);
        return isValidSlot(viaGetSlotId) ? viaGetSlotId : null;
    }

    private CarrierInfo resolveCarrierInfo(int subscriptionId) {
        Object application = getCurrentApplication();
        if (!(application instanceof Application)) {
            return new CarrierInfo("", "");
        }
        Object telephony = getTelephonyManager(application);
        if (telephony == null) {
            return new CarrierInfo("", "");
        }
        Object scopedTelephony = resolveScopedTelephony(telephony, subscriptionId);
        if (scopedTelephony == null) {
            return new CarrierInfo("", "");
        }
        String carrierName = readSimOperatorName(scopedTelephony);
        String mccMnc = readSimOperator(scopedTelephony);
        return new CarrierInfo(carrierName, mccMnc);
    }

    private Object getTelephonyManager(Object application) {
        try {
            return ReflectUtils.callMethod(application, "getSystemService", "phone");
        } catch (Throwable error) {
            logReflectionFailure("carrier:get_service", error);
            return null;
        }
    }

    Object resolveScopedTelephony(Object telephony, int subscriptionId) {
        if (subscriptionId < 0 || telephony == null) {
            return null;
        }
        try {
            return ReflectUtils.callMethod(telephony, "createForSubscriptionId", subscriptionId);
        } catch (Throwable error) {
            logReflectionFailure("carrier:create_for_subscription", error);
            return null;
        }
    }

    private String readSimOperatorName(Object scopedTelephony) {
        try {
            Object resultName = ReflectUtils.callMethod(scopedTelephony, "getSimOperatorName");
            return resultName instanceof String ? (String) resultName : "";
        } catch (Throwable error) {
            logReflectionFailure("carrier:get_name", error);
            return "";
        }
    }

    private String readSimOperator(Object scopedTelephony) {
        try {
            Object resultMccMnc = ReflectUtils.callMethod(scopedTelephony, "getSimOperator");
            return resultMccMnc instanceof String ? (String) resultMccMnc : "";
        } catch (Throwable error) {
            logReflectionFailure("carrier:get_operator", error);
            return "";
        }
    }

    private Integer callSubscriptionSlotMethod(String methodName, int subscriptionId) {
        try {
            Class<?> subscriptionManager = Class.forName("android.telephony.SubscriptionManager");
            Object result = ReflectUtils.callStaticMethod(subscriptionManager, methodName, subscriptionId);
            if (result instanceof Integer) {
                int slot = (Integer) result;
                return slot >= 0 ? slot : null;
            }
        } catch (Throwable error) {
            logReflectionFailure("subscription_slot:" + methodName, error);
        }
        return null;
    }

    private Object getCurrentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            return ReflectUtils.callStaticMethod(activityThread, "currentApplication");
        } catch (Throwable error) {
            logReflectionFailure("current_application", error);
            return null;
        }
    }

    private Integer tryReadIntMethod(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            Object value = ReflectUtils.callMethod(target, methodName);
            if (value instanceof Integer) {
                int result = (Integer) value;
                return result >= 0 ? result : null;
            }
        } catch (Throwable error) {
            logReflectionFailure("read_method:" + methodName, error);
        }
        return null;
    }

    private Integer tryReadIntField(Object target, String fieldName) {
        if (target == null) {
            return null;
        }
        try {
            Object value = ReflectUtils.getObjectField(target, fieldName);
            if (value instanceof Integer) {
                int result = (Integer) value;
                return result >= 0 ? result : null;
            }
        } catch (Throwable error) {
            logReflectionFailure("read_field:" + fieldName, error);
        }
        return null;
    }

    private void logReflectionFailure(String operation, Throwable error) {
        logger.throttledFailure(operation, error, REFLECTION_LOG_THROTTLE_MS);
    }

    private static boolean isValidSubscriptionId(Integer value) {
        return value != null && value >= 0;
    }

    private static boolean isValidSlot(Integer slot) {
        return slot != null && (slot == PRIMARY_SLOT_INDEX || slot == SECONDARY_SLOT_INDEX);
    }

    private static final class CarrierInfo {
        final String carrierName;
        final String mccMnc;

        CarrierInfo(String carrierName, String mccMnc) {
            this.carrierName = carrierName == null ? "" : carrierName;
            this.mccMnc = mccMnc == null ? "" : mccMnc;
        }
    }
}
