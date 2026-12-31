package com.wwaypoints.dev.parity;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Test-only access to package-private screens, so the shipped code needs no hooks for the comparison. */
final class ParityReflect {
	private ParityReflect() {
	}

	static Object read(Object owner, String name) {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			try {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				return field.get(owner);
			} catch (NoSuchFieldException absentHere) {
				// Search the superclass.
			} catch (IllegalAccessException failure) {
				throw new IllegalStateException("Cannot read " + name, failure);
			}
		}
		return null;
	}

	static void write(Object owner, String name, Object value) {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			try {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				field.set(owner, value);
				return;
			} catch (NoSuchFieldException absentHere) {
				// Search the superclass.
			} catch (IllegalAccessException failure) {
				throw new IllegalStateException("Cannot write " + name, failure);
			}
		}
		throw new IllegalStateException("No field " + name + " in " + owner.getClass());
	}

	/** Calls the first method with that name whose parameters accept the arguments. */
	static Object call(Object owner, String name, Object... arguments) throws Exception {
		for (Class<?> type = owner instanceof Class<?> c ? c : owner.getClass(); type != null; type = type.getSuperclass()) {
			for (Method method : type.getDeclaredMethods()) {
				if (!method.getName().equals(name) || !accepts(method.getParameterTypes(), arguments)) continue;
				method.setAccessible(true);
				return method.invoke(owner instanceof Class<?> ? null : owner, arguments);
			}
		}
		throw new NoSuchMethodException(owner + "." + name);
	}

	static Object create(String className, Object... arguments) throws Exception {
		for (Constructor<?> constructor : Class.forName(className).getDeclaredConstructors()) {
			if (!accepts(constructor.getParameterTypes(), arguments)) continue;
			constructor.setAccessible(true);
			return constructor.newInstance(arguments);
		}
		throw new NoSuchMethodException(className);
	}

	private static boolean accepts(Class<?>[] types, Object[] arguments) {
		if (types.length != arguments.length) return false;
		for (int i = 0; i < types.length; i++) {
			Object argument = arguments[i];
			if (types[i].isPrimitive()) {
				if (argument == null || types[i] != unboxed(argument.getClass())) return false;
			} else if (argument != null && !types[i].isInstance(argument)) {
				return false;
			}
		}
		return true;
	}

	private static Class<?> unboxed(Class<?> type) {
		return java.lang.invoke.MethodType.methodType(type).unwrap().returnType();
	}
}
