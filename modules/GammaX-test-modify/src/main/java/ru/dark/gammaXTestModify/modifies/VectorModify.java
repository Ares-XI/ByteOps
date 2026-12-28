package ru.dark.gammaXTestModify.modifies;

import io.byteops.modify.*;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import ru.dark.gammaXTestModify.VectorAccessor;

import java.util.Random;

@Modify(Vector.class)
public abstract class VectorModify implements VectorAccessor {
    @Provide @Visible protected double x;
    @Provide @Visible protected double y;
    @Provide @Visible protected double z;

    @Provide private static final double epsilon = 0;
    @Provide private static Random random = new Random();

    @Extend private final String name_903e8i2193u20193u02918;
    @Extend public double myCustomValue_903e8i2193u20193u02918;

    @Provide
    public Vector add(@NotNull Vector vec) {
        return null;
    }

    @Extend
    @Override
    public String getName_903e8i2193u20193u02918() {
        return name_903e8i2193u20193u02918;
    }

    @Extend
    @Override
    public double getMyCustomValue_903e8i2193u20193u02918() {
        return myCustomValue_903e8i2193u20193u02918;
    }

    @Extend
    @Override
    public void setMyCustomValue_903e8i2193u20193u02918(double newMyCustomValue) {
        myCustomValue_903e8i2193u20193u02918 = newMyCustomValue;
    }

    @Extend
    @Override
    public void myInvoke_d21bh789d2h198pdhj189dh12890d() {
        System.out.println("Current vector: ");
        System.out.println("x: " + x);
        System.out.println("y: " + y);
        System.out.println("z: " + z);

        Vector added = add(new Vector(epsilon, 123, random.nextDouble()));

        System.out.println("New vector: ");
        System.out.println("x: " + added.getX());
        System.out.println("y: " + added.getY());
        System.out.println("z: " + added.getZ());
    }

    @Constructor
    public VectorModify(String string) {
        System.out.println("inited Vector with string: " + string);
        this.name_903e8i2193u20193u02918 = string;
        this.x = 0;
        this.y = 0;
        this.z = 0;
    }
}
