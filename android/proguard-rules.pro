# libGDX
-dontwarn android.support.**
-dontwarn com.badlogic.gdx.backends.android.invoke.ApplicationInvoker
-dontwarn com.badlogic.gdx.utils.GdxBuild
-dontwarn com.badlogic.gdx.jnigen.BuildTarget*
-keep class com.badlogic.gdx.graphics.g2d.freetype.FreeType* { *; }
-keepclassmembers class com.badlogic.gdx.backends.android.AndroidInput* {
    <init>(com.badlogic.gdx.Application, android.content.Context, java.lang.Object, com.badlogic.gdx.backends.android.AndroidApplicationConfiguration);
}

# Game data is parsed by our own JSON reader (no reflection), so nothing else needs keeping.
