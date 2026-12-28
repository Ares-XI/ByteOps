package ru.dark.gammaXTestModify;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class GammaXTestModify extends JavaPlugin {

    @Override
    public void onEnable() {
        System.out.println("RUN TEST: ");
        Vector test = new Vector();
        Class<?> clazz = test.getClass();
        if(test instanceof VectorAccessor accessor) {
            System.out.println("casted");
            System.out.println("my custom value: " + accessor.getMyCustomValue_903e8i2193u20193u02918());
            System.out.println("name value: " + accessor.getName_903e8i2193u20193u02918());
            System.out.println("set new my custom value: " + 123213);
            accessor.setMyCustomValue_903e8i2193u20193u02918(123213);
            System.out.println("new my custom value: " + accessor.getMyCustomValue_903e8i2193u20193u02918());
            accessor.myInvoke_d21bh789d2h198pdhj189dh12890d();
            System.out.println("after my invoke: " + test.getX() + " " + test.getY() + " " + test.getZ());
            try {
                Constructor<?> constructor = clazz.getConstructor(String.class);
                Vector newVector = ((Vector) constructor.newInstance("a"));
                if(newVector instanceof VectorAccessor newAccessor) {
                    System.out.println(newAccessor.getName_903e8i2193u20193u02918());
                    System.out.println(newVector.getX());
                    System.out.println(newVector.getY());
                    System.out.println(newVector.getZ());
                }
            } catch (NoSuchMethodException | InvocationTargetException | InstantiationException | IllegalAccessException ignored) {
                System.out.println("Ошибка конструктор не найден");
            }
            return;
        }
        System.out.println("not casted");
        System.out.println("fields:");
        for (Field f: clazz.getFields()) System.out.println(f.getName());
        System.out.println("declared fields:");
        for (Field f: clazz.getDeclaredFields()) System.out.println(f.getName());
        System.out.println("get declared methods:");
        for (Method m: clazz.getDeclaredMethods()) System.out.println(m.getName());
    }
}
