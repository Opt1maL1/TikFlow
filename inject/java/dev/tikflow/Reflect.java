package dev.tikflow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lock-free cached reflection helper with negative caching.
 * Avoids repeated Class.getMethod/getField scans and string concatenation on hot paths.
 */
final class Reflect {

    private static final Object MISSING = new Object();

    private static final ConcurrentHashMap<Class<?>, ConcurrentHashMap<String, Object>> FIELDS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, ConcurrentHashMap<String, Object>> ZERO_ARG_METHODS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, ConcurrentHashMap<String, Object>> TYPED_METHODS =
            new ConcurrentHashMap<>();

    private Reflect() {}

    static Field field(Class<?> type, String name) {
        if (type == null || name == null) return null;
        ConcurrentHashMap<String, Object> map = FIELDS.computeIfAbsent(type, k -> new ConcurrentHashMap<>());
        Object cached = map.get(name);
        if (cached == MISSING) return null;
        if (cached instanceof Field) return (Field) cached;
        Field found = findField(type, name);
        map.putIfAbsent(name, found != null ? found : MISSING);
        return found;
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field f = type.getField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException ignored) {
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    static Object getField(Object target, String name) {
        if (target == null || name == null) return null;
        Field f = field(target.getClass(), name);
        if (f == null) return null;
        try {
            return f.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Method method(Class<?> type, String name) {
        if (type == null || name == null) return null;
        ConcurrentHashMap<String, Object> map = ZERO_ARG_METHODS.computeIfAbsent(type, k -> new ConcurrentHashMap<>());
        Object cached = map.get(name);
        if (cached == MISSING) return null;
        if (cached instanceof Method) return (Method) cached;
        Method found = findMethod(type, name);
        map.putIfAbsent(name, found != null ? found : MISSING);
        return found;
    }

    static Method method(Class<?> type, String name, Class<?>... params) {
        if (params == null || params.length == 0) return method(type, name);
        if (type == null || name == null) return null;
        StringBuilder key = new StringBuilder(name).append('(');
        for (Class<?> p : params) key.append(p == null ? "null" : p.getName()).append(',');
        key.append(')');
        String sig = key.toString();
        ConcurrentHashMap<String, Object> map = TYPED_METHODS.computeIfAbsent(type, k -> new ConcurrentHashMap<>());
        Object cached = map.get(sig);
        if (cached == MISSING) return null;
        if (cached instanceof Method) return (Method) cached;
        Method found = findMethod(type, name, params);
        map.putIfAbsent(sig, found != null ? found : MISSING);
        return found;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        try {
            Method m = type.getMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException ignored) {
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    static Object call(Object target, String name) {
        if (target == null || name == null) return null;
        Method m = method(target.getClass(), name);
        if (m == null) return null;
        try {
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Object call(Object target, String name, Class<?>[] paramTypes, Object... args) throws Exception {
        if (target == null || name == null) return null;
        Method m = method(target.getClass(), name, paramTypes);
        if (m == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
        return m.invoke(target, args);
    }

    static Class<?> classForName(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
