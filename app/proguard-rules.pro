-repackageclasses 'nk'
-allowaccessmodification
# The framework APIs are compileOnly.
-dontwarn de.robv.android.xposed.**
-dontwarn io.github.libxposed.**

# Loader entries are named by the entry metadata; the profile is loaded by name from :core:loader.
-keep class io.github.nuke.oss.loader.xposed82.Xposed82Entry { <init>(); public *; }
-keep class io.github.nuke.oss.loader.libxposed102.Libxposed102Entry { <init>(); public *; }
# Xposed82Entry calls it by name from another class loader.
-keep class io.github.nuke.oss.assembly.Activation { public static void report(java.lang.String); }
# native/zygisk/src/jni.rs has these names and signatures.
-keep class io.github.nuke.oss.loader.zygisk.ZygiskEntry { public static java.lang.String bootstrap(java.lang.String, java.lang.String); }
-keep class io.github.nuke.oss.backend.lsplant.JniLsplantDriver { native <methods>; }
-keep class io.github.nuke.oss.backend.lsplant.LsplantBridge { public java.lang.Object invoke(java.lang.Object[]); }
-keep class io.github.nuke.oss.assembly.ApplicationLoaderProfile { <init>(); }
# R8 cannot see the compileOnly framework types these extend, so it would strip their overrides.
-keep class io.github.nuke.oss.backend.xposed82.FrameworkXposed82Driver$MethodHook { *; }
-keep class io.github.nuke.oss.backend.libxposed102.Libxposed102Backend$Hooker { *; }
# native/guard/src/jni.rs exports the method under this name.
-keep class io.github.nuke.oss.loader.SignatureGuard { native <methods>; }
# So does native/risk/src/jni.rs.
-keep class io.github.nuke.oss.assembly.DeviceCheck { native <methods>; }

# libsilk_codec.so exports its functions under this name.
-keep class me.yun.silk.SilkCodec { native <methods>; }

# Stack traces can be read again with the build's mapping (docs/13 section 3); the names of the source files stay out.
-keepattributes LineNumberTable,SourceFile
-renamesourcefileattribute nk
-assumenosideeffects class io.github.nuke.oss.runtime.log.Log { void v(...); void d(...); }
