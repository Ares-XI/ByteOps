package io.byteops.internal.instrumentation;

import io.byteops.internal.format.ModifyClass;
import io.byteops.shadow.ShadowUtils;
import org.jetbrains.annotations.ApiStatus;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

@ApiStatus.Internal
public abstract class DataCacheRegistry {
    private static volatile DataCacheRegistry instance;

    public static DataCacheRegistry getInstance() {
        return instance;
    }

    protected static void setInstance(DataCacheRegistry instance) {
        if(instance.getClass().equals(ShadowUtils.SHADOW_CACHE_REGISTRY)) DataCacheRegistry.instance = instance;
    }

    protected final List<ModifyClass> modifyClasses = new CopyOnWriteArrayList<>();

    public ModifyClass[] getCache() {
        return modifyClasses.toArray(new ModifyClass[0]);
    }

    public boolean hasTarget(Class<?> targetClass) {
        return targetClass != null && hasTargetName(targetClass.getName().replace('.', '/'));
    }

    /** @param internalName internal name of the target class, e.g. {@code org/bukkit/util/Vector} */
    public boolean hasTargetName(String internalName) {
        if (internalName == null) return false;
        for (ModifyClass modifyClass : modifyClasses) if (modifyClass != null && modifyClass.getTarget() != null && modifyClass.getTarget().internalName().equals(internalName)) return true;
        return false;
    }

    protected void clear() {
        modifyClasses.clear();
    }

    public boolean isTargetPath(String className) {
        if (className == null) return false;
        for(ModifyClass modifyClass: modifyClasses) if(modifyClass != null && modifyClass.getTarget() != null && modifyClass.getTarget().binaryName().equals(className)) return true;
        return false;
    }
}
