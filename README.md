# SyxModSetup

This is a maven plugin which should improve the Songs of Syx modding experience.

It will automatically add the game jar as a dependency and allows you to do build and deploy a ready-to-go distribution of your mod.

It can also copy the files into your games mod directory and upload your mod to the Steam Workshop if you want to do so (Steam client has to be running).

If you use [SyxMixinLoader](https://github.com/Lauriichan/SyxMixinLoader) it can also apply your accesswidener directly in IDE so you can develop with your mind at ease :)

```xml
<pluginRepositories>
  <pluginRepository>
    <id>lauriichan-release</id>
    <name>Lauriichan Maven Repository</name>
    <url>https://maven.lauriichan.me/release</url>
  </pluginRepository>
</pluginRepositories>
```

```xml
<build>
  <plugins>
    <plugin>
      <groupId>me.lauriichan.songsofsyx.maven</groupId>
      <artifactId>syxmodsetup</artifactId>
      <version>1.0.0</version>
      <extensions>true</extensions>
    </plugin>
  </plugins>
</build>
```
