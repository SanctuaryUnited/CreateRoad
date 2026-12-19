package com.sanctuary.roads.client;

public final class IrisShader {
    private static final java.lang.reflect.Method INSTANCE=find("getInstance");
    private static final java.lang.reflect.Method IN_USE=find("isShaderPackInUse");
    private static final java.lang.reflect.Method SHADOW_PASS=find("isRenderingShadowPass");

    private static java.lang.reflect.Method find(String name){
        try{
            return Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod(name);
        }catch(ReflectiveOperationException|LinkageError absent){
            return null;
        }
    }

    static boolean active(){
        return query(IN_USE);
    }

    public static boolean shadowPass(){
        return query(SHADOW_PASS);
    }

    private static boolean query(java.lang.reflect.Method flag){
        if(INSTANCE==null||flag==null)return false;
        try{
            return Boolean.TRUE.equals(flag.invoke(INSTANCE.invoke(null)));
        }catch(ReflectiveOperationException|LinkageError unavailable){
            return false;
        }
    }
}
