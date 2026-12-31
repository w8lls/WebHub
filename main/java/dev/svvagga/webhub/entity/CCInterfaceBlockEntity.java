/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.entity;

/*
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dev.svvagga.webhub.core.CCArguments;
import dev.svvagga.webhub.core.IComputerArgs;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
public class CCInterfaceBlockEntity extends AbstractInterfaceBlockEntity implements IPeripheral {
    private static final String[] METHOD_NAMES;
    private static final Method[] METHODS;

    static {
        ArrayList<String> names = new ArrayList<>();
        ArrayList<Method> methods = new ArrayList<>();
        Method[] src = AbstractInterfaceBlockEntity.class.getMethods();

        for(Method m: src) {
            if(m.getAnnotation(AbstractInterfaceBlockEntity.ComputerFunc.class) != null) {
                if(m.getParameterCount() != 1 || m.getParameterTypes()[0] != IComputerArgs.class)
                    throw new RuntimeException("Found @ComputerFunc method with invalid arguments");

                if(m.getReturnType() != Object[].class)
                    throw new RuntimeException("Found @ComputerFunc method with invalid return type");

                names.add(m.getName());
                methods.add(m);
            }
        }

        METHOD_NAMES = names.toArray(new String[0]);
        METHODS = methods.toArray(new Method[0]);
    }

    @NotNull
    @Override
    public String getType() {
        return "webhub";
    }

    @NotNull
    @Override
    public String[] getMethodNames() {
        return METHOD_NAMES;
    }
    @Nullable
    @Override
    public Object[] callMethod(@NotNull IComputerAccess ca, @NotNull ILuaContext ctx, int mid, @NotNull Object[] args) throws LuaException, InterruptedException {
        try {
            return (Object[]) METHODS[mid].invoke(this, new CCArguments(args));
        } catch(IllegalAccessException e) {
            throw new RuntimeException(e);
        } catch(InvocationTargetException e) {
            if(e.getCause() instanceof IllegalArgumentException)
                throw new LuaException(e.getCause().getMessage());
            else
                throw new RuntimeException(e.getCause());
        }
    }
    @Override
    public boolean equals(@Nullable IPeripheral periph) {
        return periph == this;
    }
}*/
