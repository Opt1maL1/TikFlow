package dev.tikflow;

/** Small verified model accessors backed by cached Reflect lookups. */
final class NativeRead {
    private NativeRead() {}

    static Object get(Object object, String name) {
        return Reflect.call(object, name);
    }

    static Object field(Object object, String name) {
        return Reflect.getField(object, name);
    }

    static long number(Object object) {
        return object instanceof Number ? ((Number) object).longValue() : 0;
    }

    static String string(Object object) {
        return object instanceof String ? (String) object : "";
    }

    static String uid(Object user) {
        return string(get(user, "getUid"));
    }

    static String aid(Object post) {
        return string(get(post, "getAid"));
    }

    static Object item(Object component) {
        // 47.2.41: ReusedAssem.LLJJJJLIIL -> 1B0Z.LL is VideoItemParams.
        Object payload = field(field(component, "LLJJJJLIIL"), "LL");
        if (payload != null) return payload;
        try {
            Class<?> type = Reflect.classForName("com.bytedance.assem.arch.reused.ReusedAssem");
            Class<?> helper = Reflect.classForName("X.0cP2");
            if (type == null || helper == null) return null;
            java.lang.reflect.Method m = Reflect.method(helper, "LIZ", type);
            return m == null ? null : m.invoke(null, component);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void floating(Object object, String name, float value) throws Exception {
        Reflect.call(object, name, new Class<?>[] {float.class}, value);
    }
}
