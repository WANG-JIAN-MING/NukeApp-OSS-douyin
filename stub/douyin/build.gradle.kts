plugins {
    id("nuke.java.library")
}

// The few Android names that Douyin's signatures mention. They only serve to compile this module and are not in its jar;
// whoever uses the stubs has the real Android.
val android = sourceSets.create("android")

dependencies {
    compileOnly(android.output)
}
