package org.leolo.nrinfo;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

public class ArchTypeChecker {

    private final String [] STATIC_METHOD_CLASSES = {
            "org.leolo.nrinfo.util.ScheduleUtil"
    };

    private final String [] PRIVATE_CONSTRUCTOR_CLASSES = {
            "org.leolo.nrinfo.util.ScheduleUtil"
    };

    @Test
    public void testStaticMethod() throws ClassNotFoundException {
        for (String className : STATIC_METHOD_CLASSES) {
            Class<?> clazz = Class.forName(className);
            for (Method method : clazz.getDeclaredMethods()) {
                assertTrue(
                        Modifier.isStatic(method.getModifiers()),
                        "Method " + method.getName() + " should be static"
                );
            }
        }
    }

    @Test
    public void testPrivateConstructor() throws ClassNotFoundException {
        for (String className : PRIVATE_CONSTRUCTOR_CLASSES) {
            Class<?> clazz = Class.forName(className);
            for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
                assertTrue(
                        Modifier.isPrivate(constructor.getModifiers()),
                        "Constructor " + constructor.getName() + " should be private"
                );
            }
        }
    }

}
