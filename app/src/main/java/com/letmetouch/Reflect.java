package com.letmetouch;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class Reflect {
    private static final String TAG = "LMT";

    private Reflect() {
    }

    public static Class<?> findClass(String name, ClassLoader loader) {
        try {
            return Class.forName(name, false, loader);
        } catch (Throwable error) {
            log("Class not found: " + name);
            return null;
        }
    }

    /**
     * Finds a declared method by name and parameter count, walking up the class hierarchy.
     */
    public static Method findMethod(Class<?> type, String name, int parameterCount) {
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name)
                        && method.getParameterCount() == parameterCount) {
                    try {
                        method.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        log("Method not found: " + (type == null ? "null" : type.getName())
                + "#" + name + "/" + parameterCount);
        return null;
    }

    public static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        log("Field not found: " + (type == null ? "null" : type.getName()) + "#" + name);
        return null;
    }

    public static Object get(Object target, String fieldName) {
        Field field = findField(target.getClass(), fieldName);
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable error) {
            log("Get failed: " + fieldName + ": " + error);
            return null;
        }
    }

    public static void log(String message) {
        Log.i(TAG, message);
    }
}
