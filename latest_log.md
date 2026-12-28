```bash
=====================================
|| GammaX started! Version: 1.0-alpha
=====================================
WARNING: A restricted method in java.lang.System has been called
WARNING: java.lang.System::load has been called by io.byteops.shadow.ShadowUtils in an unnamed module (file:/C:/Servers/GammaX/gamma/GammaX-test-boot-1.0.0.jar)
WARNING: Use --enable-native-access=ALL-UNNAMED to avoid a warning for callers in this module
WARNING: Restricted methods will be blocked in a future release unless native access is enabled

Find 1 gamma.json files
Start parsing

[Parser]: visted class: ru.dark.gammaXTestModify.modifies.VectorModify

io.byteops.internal.exceptions.ModifyFormatException: @Provide field modifiers mismatch: x
        at io.byteops.shadow.ShadowCacheRegistry.validateProvideField(ShadowCacheRegistry.java:460)
        at io.byteops.shadow.ShadowCacheRegistry.loadCache(ShadowCacheRegistry.java:177)
        at io.byteops.shadow.ShadowUtils.initAll(ShadowUtils.java:46)
        at io.byteops.internal.InternalBootManager.init(InternalBootManager.java:77)
        at io.byteops.boot.BootManager.init(BootManager.java:32)
        at io.gammax.GammaStart.premain(GammaStart.java:36)
        at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:104)
        at java.base/java.lang.reflect.Method.invoke(Method.java:565)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndStartAgent(InstrumentationImpl.java:544)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndCallPremain(InstrumentationImpl.java:556)
io.byteops.internal.exceptions.ModifyFormatException: @Provide field modifiers mismatch: y
        at io.byteops.shadow.ShadowCacheRegistry.validateProvideField(ShadowCacheRegistry.java:460)
        at io.byteops.shadow.ShadowCacheRegistry.loadCache(ShadowCacheRegistry.java:177)
        at io.byteops.shadow.ShadowUtils.initAll(ShadowUtils.java:46)
        at io.byteops.internal.InternalBootManager.init(InternalBootManager.java:77)
        at io.byteops.boot.BootManager.init(BootManager.java:32)
        at io.gammax.GammaStart.premain(GammaStart.java:36)
        at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:104)
        at java.base/java.lang.reflect.Method.invoke(Method.java:565)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndStartAgent(InstrumentationImpl.java:544)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndCallPremain(InstrumentationImpl.java:556)
io.byteops.internal.exceptions.ModifyFormatException: @Provide field modifiers mismatch: z
        at io.byteops.shadow.ShadowCacheRegistry.validateProvideField(ShadowCacheRegistry.java:460)
        at io.byteops.shadow.ShadowCacheRegistry.loadCache(ShadowCacheRegistry.java:177)
        at io.byteops.shadow.ShadowUtils.initAll(ShadowUtils.java:46)
        at io.byteops.internal.InternalBootManager.init(InternalBootManager.java:77)
        at io.byteops.boot.BootManager.init(BootManager.java:32)
        at io.gammax.GammaStart.premain(GammaStart.java:36)
        at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:104)
        at java.base/java.lang.reflect.Method.invoke(Method.java:565)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndStartAgent(InstrumentationImpl.java:544)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndCallPremain(InstrumentationImpl.java:556)
io.byteops.internal.exceptions.ModifyFormatException: @Provide method modifiers mismatch: add
        at io.byteops.shadow.ShadowCacheRegistry.validateProvideMethod(ShadowCacheRegistry.java:478)
        at io.byteops.shadow.ShadowCacheRegistry.loadCache(ShadowCacheRegistry.java:227)
        at io.byteops.shadow.ShadowUtils.initAll(ShadowUtils.java:46)
        at io.byteops.internal.InternalBootManager.init(InternalBootManager.java:77)
        at io.byteops.boot.BootManager.init(BootManager.java:32)
        at io.gammax.GammaStart.premain(GammaStart.java:36)
        at java.base/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(DirectMethodHandleAccessor.java:104)
        at java.base/java.lang.reflect.Method.invoke(Method.java:565)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndStartAgent(InstrumentationImpl.java:544)
        at java.instrument/sun.instrument.InstrumentationImpl.loadClassAndCallPremain(InstrumentationImpl.java:556)
[Parser]: serialize ProvideField:
- name: epsilon
- type: double

[Parser]: serialize ProvideField:
- name: random
- type: class java.util.Random

[Parser]: serialize ExtendField:
- name: name_903e8i2193u20193u02918
- type: class java.lang.String

[Parser]: serialize ExtendField:
- name: myCustomValue_903e8i2193u20193u02918
- type: double

[Parser]: serialize ExtendMethod:
- name: getMyCustomValue_903e8i2193u20193u02918
- parameters: []
- return type: double

[Parser]: serialize ExtendMethod:
- name: myInvoke_d21bh789d2h198pdhj189dh12890d
- parameters: []
- return type: void

[Parser]: serialize ExtendMethod:
- name: getName_903e8i2193u20193u02918
- parameters: []
- return type: class java.lang.String

[Parser]: serialize ExtendMethod:
- name: setMyCustomValue_903e8i2193u20193u02918
- parameters: [double arg0]
- return type: void

[Parser]: serialize ExtendConstructor:
- constructor: public ru.dark.gammaXTestModify.modifies.VectorModify(java.lang.String)

[Parser]: serialize Implementation:
- interface: io.byteops.internal.format.functional.InterfaceImplementation

Starting org.bukkit.craftbukkit.Main
WARNING: A terminally deprecated method in sun.misc.Unsafe has been called
WARNING: sun.misc.Unsafe::allocateMemory has been called by io.netty.util.internal.PlatformDependent0$2 (file:/C:/Servers/GammaX/libraries/io/netty/netty-common/4.1.118.Final/netty-common-4.1.118.Final.jar)
WARNING: Please consider reporting this to the maintainers of class io.netty.util.internal.PlatformDependent0$2
WARNING: sun.misc.Unsafe::allocateMemory will be removed in a future release
[19:12:07 INFO]: [bootstrap] Running Java 25 (Java HotSpot(TM) 64-Bit Server VM 25.0.4+7-LTS-189; Oracle Corporation null) on Windows 11 10.0 (amd64)
[19:12:07 INFO]: [bootstrap] Loading Purpur 1.21.7-2472-HEAD@4d5a8e6 (2025-07-07T00:00:52Z) for Minecraft 1.21.7
[19:12:07 INFO]: [PluginInitializerManager] Initializing plugins...
[19:12:07 INFO]: [PluginRemapper] Remapping plugin 'plugins\GammaX-test-modify-1.0.0.jar'...
[19:12:07 INFO]: [PluginRemapper] Done remapping plugin 'plugins\GammaX-test-modify-1.0.0.jar' in 296ms.
[19:12:08 INFO]: [PluginInitializerManager] Initialized 1 plugin
[19:12:08 INFO]: [PluginInitializerManager] Bukkit plugins (1):
 - GammaX-test-modify (1.0.0)
[19:12:11 INFO]: Environment: Environment[sessionHost=https://sessionserver.mojang.com, servicesHost=https://api.minecraftservices.com, name=PROD]
[19:12:11 ERROR]: Failed to request yggdrasil public key
com.mojang.authlib.exceptions.MinecraftClientException: Failed to read from https://api.minecraftservices.com/publickeys due to Cannot assign requested address: getsockopt
        at com.mojang.authlib.minecraft.client.MinecraftClient.readInputStream(MinecraftClient.java:111) ~[authlib-6.0.58.jar:?]
        at com.mojang.authlib.minecraft.client.MinecraftClient.get(MinecraftClient.java:56) ~[authlib-6.0.58.jar:?]
        at com.mojang.authlib.yggdrasil.YggdrasilServicesKeyInfo.fetch(YggdrasilServicesKeyInfo.java:114) ~[authlib-6.0.58.jar:?]
        at com.mojang.authlib.yggdrasil.YggdrasilServicesKeyInfo$1.run(YggdrasilServicesKeyInfo.java:89) ~[authlib-6.0.58.jar:?]
        at java.base/java.util.concurrent.Executors$RunnableAdapter.call(Executors.java:545) ~[?:?]
        at java.base/java.util.concurrent.FutureTask.run(FutureTask.java:328) ~[?:?]
        at java.base/java.util.concurrent.ScheduledThreadPoolExecutor$ScheduledFutureTask.run(ScheduledThreadPoolExecutor.java:309) ~[?:?]
        at java.base/java.util.concurrent.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:1090) ~[?:?]
        at java.base/java.util.concurrent.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:614) ~[?:?]
        at java.base/java.lang.Thread.run(Thread.java:1474) ~[?:?]
Caused by: java.net.BindException: Cannot assign requested address: getsockopt
        at java.base/sun.nio.ch.Net.pollConnect(Native Method) ~[?:?]
        at java.base/sun.nio.ch.Net.pollConnectNow(Net.java:639) ~[?:?]
        at java.base/sun.nio.ch.NioSocketImpl.timedFinishConnect(NioSocketImpl.java:543) ~[?:?]
        at java.base/sun.nio.ch.NioSocketImpl.connect(NioSocketImpl.java:594) ~[?:?]
        at java.base/java.net.SocksSocketImpl.connect(SocksSocketImpl.java:284) ~[?:?]
        at java.base/java.net.Socket.connect(Socket.java:659) ~[?:?]
        at java.base/sun.security.ssl.SSLSocketImpl.connect(SSLSocketImpl.java:304) ~[?:?]
        at java.base/sun.net.NetworkClient.doConnect(NetworkClient.java:161) ~[?:?]
        at java.base/sun.net.www.http.HttpClient.openServer(HttpClient.java:516) ~[?:?]
        at java.base/sun.net.www.http.HttpClient.openServer(HttpClient.java:604) ~[?:?]
        at java.base/sun.net.www.protocol.https.HttpsClient.<init>(HttpsClient.java:206) ~[?:?]
        at java.base/sun.net.www.protocol.https.HttpsClient.New(HttpsClient.java:288) ~[?:?]
        at java.base/sun.net.www.protocol.https.AbstractDelegateHttpsURLConnection.getNewHttpClient(AbstractDelegateHttpsURLConnection.java:196) ~[?:?]
        at java.base/sun.net.www.protocol.http.HttpURLConnection.plainConnect0(HttpURLConnection.java:1008) ~[?:?]
        at java.base/sun.net.www.protocol.http.HttpURLConnection.plainConnect(HttpURLConnection.java:899) ~[?:?]
        at java.base/sun.net.www.protocol.http.HttpURLConnection.connect(HttpURLConnection.java:872) ~[?:?]
        at java.base/sun.net.www.protocol.https.AbstractDelegateHttpsURLConnection.connect(AbstractDelegateHttpsURLConnection.java:181) ~[?:?]
        at java.base/sun.net.www.protocol.http.HttpURLConnection.getInputStream0(HttpURLConnection.java:1377) ~[?:?]
        at java.base/sun.net.www.protocol.http.HttpURLConnection.getInputStream(HttpURLConnection.java:1302) ~[?:?]
        at java.base/java.net.HttpURLConnection.getResponseCode(HttpURLConnection.java:493) ~[?:?]
        at java.base/sun.net.www.protocol.https.HttpsURLConnectionImpl.getResponseCode(HttpsURLConnectionImpl.java:307) ~[?:?]
        at com.mojang.authlib.minecraft.client.MinecraftClient.readInputStream(MinecraftClient.java:82) ~[authlib-6.0.58.jar:?]
        ... 9 more
[19:12:12 INFO]: Loaded 1407 recipes
[19:12:12 INFO]: Loaded 1520 advancements
[19:12:12 INFO]: [ca.spottedleaf.dataconverter.minecraft.datatypes.MCTypeRegistry] Initialising converters for DataConverter...
[19:12:12 INFO]: [ca.spottedleaf.dataconverter.minecraft.datatypes.MCTypeRegistry] Finished initialising converters for DataConverter in 241,4ms
[19:12:12 INFO]: Starting minecraft server version 1.21.7
[19:12:12 INFO]: Loading properties
[ByteOps][ExtendMethod] failed to apply @Extend ru/dark/gammaXTestModify/modifies/VectorModify.myInvoke_d21bh789d2h198pdhj189dh12890d()V in org/bukkit/util/Vector
io.byteops.internal.exceptions.ModifyFormatException: unresolved @Extend field reference: ru/dark/gammaXTestModify/modifies/VectorModify.x:D
        at io.byteops.internal.format.functional.ExtendMethodProcessor.remapFieldInsn(ExtendMethodProcessor.java:260)
        at io.byteops.internal.format.functional.ExtendMethodProcessor.remapMethod(ExtendMethodProcessor.java:190)
        at io.byteops.internal.format.functional.ExtendMethodProcessor.apply(ExtendMethodProcessor.java:147)
        at io.byteops.internal.format.functional.ExtendMethod.modify(ExtendMethod.java:35)
        at io.byteops.shadow.ShadowModifyTransformer.transformClass(ShadowModifyTransformer.java:96)
        at io.byteops.shadow.ShadowModifyTransformer.transform(ShadowModifyTransformer.java:33)
        at java.instrument/java.lang.instrument.ClassFileTransformer.transform(ClassFileTransformer.java:257)
        at java.instrument/sun.instrument.TransformerManager.transform(TransformerManager.java:188)
        at java.instrument/sun.instrument.InstrumentationImpl.transform(InstrumentationImpl.java:594)
        at java.base/java.lang.ClassLoader.defineClass1(Native Method)
        at java.base/java.lang.ClassLoader.defineClass(ClassLoader.java:962)
        at java.base/java.security.SecureClassLoader.defineClass(SecureClassLoader.java:144)
        at java.base/java.net.URLClassLoader.defineClass(URLClassLoader.java:454)
        at java.base/java.net.URLClassLoader.findClass(URLClassLoader.java:367)
        at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:557)
        at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:490)
        at org.bukkit.configuration.serialization.ConfigurationSerialization.<clinit>(ConfigurationSerialization.java:36)
        at org.bukkit.craftbukkit.CraftServer.<clinit>(CraftServer.java:402)
        at net.minecraft.server.players.PlayerList.<init>(PlayerList.java:140)
        at net.minecraft.server.dedicated.DedicatedPlayerList.<init>(DedicatedPlayerList.java:16)
        at net.minecraft.server.dedicated.DedicatedServer.initServer(DedicatedServer.java:166)
        at net.minecraft.server.MinecraftServer.runServer(MinecraftServer.java:1179)
        at net.minecraft.server.MinecraftServer.lambda$spin$2(MinecraftServer.java:313)
        at java.base/java.lang.Thread.run(Thread.java:1474)
[ByteOps][Transformer] failed to apply modification ru.dark.gammaXTestModify.modifies.VectorModify to org/bukkit/util/Vector, all changes of this modification were rolled back
io.byteops.internal.exceptions.ModifyFormatException: unresolved @Extend field reference: ru/dark/gammaXTestModify/modifies/VectorModify.x:D
        at io.byteops.internal.format.functional.ExtendMethodProcessor.remapFieldInsn(ExtendMethodProcessor.java:260)
        at io.byteops.internal.format.functional.ExtendMethodProcessor.remapMethod(ExtendMethodProcessor.java:190)
        at io.byteops.internal.format.functional.ExtendMethodProcessor.apply(ExtendMethodProcessor.java:147)
        at io.byteops.internal.format.functional.ExtendMethod.modify(ExtendMethod.java:35)
        at io.byteops.shadow.ShadowModifyTransformer.transformClass(ShadowModifyTransformer.java:96)
        at io.byteops.shadow.ShadowModifyTransformer.transform(ShadowModifyTransformer.java:33)
        at java.instrument/java.lang.instrument.ClassFileTransformer.transform(ClassFileTransformer.java:257)
        at java.instrument/sun.instrument.TransformerManager.transform(TransformerManager.java:188)
        at java.instrument/sun.instrument.InstrumentationImpl.transform(InstrumentationImpl.java:594)
        at java.base/java.lang.ClassLoader.defineClass1(Native Method)
        at java.base/java.lang.ClassLoader.defineClass(ClassLoader.java:962)
        at java.base/java.security.SecureClassLoader.defineClass(SecureClassLoader.java:144)
        at java.base/java.net.URLClassLoader.defineClass(URLClassLoader.java:454)
        at java.base/java.net.URLClassLoader.findClass(URLClassLoader.java:367)
        at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:557)
        at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:490)
        at org.bukkit.configuration.serialization.ConfigurationSerialization.<clinit>(ConfigurationSerialization.java:36)
        at org.bukkit.craftbukkit.CraftServer.<clinit>(CraftServer.java:402)
        at net.minecraft.server.players.PlayerList.<init>(PlayerList.java:140)
        at net.minecraft.server.dedicated.DedicatedPlayerList.<init>(DedicatedPlayerList.java:16)
        at net.minecraft.server.dedicated.DedicatedServer.initServer(DedicatedServer.java:166)
        at net.minecraft.server.MinecraftServer.runServer(MinecraftServer.java:1179)
        at net.minecraft.server.MinecraftServer.lambda$spin$2(MinecraftServer.java:313)
        at java.base/java.lang.Thread.run(Thread.java:1474)
[19:12:12 INFO]: This server is running Purpur version 1.21.7-2472-HEAD@4d5a8e6 (2025-07-07T00:00:52Z) (Implementing API version 1.21.7-R0.1-SNAPSHOT)
[19:12:12 INFO]: [spark] This server bundles the spark profiler. For more information please visit https://docs.papermc.io/paper/profiling
[19:12:12 INFO]: Server Ping Player Sample Count: 12
[19:12:12 INFO]: Using 4 threads for Netty based IO
[19:12:13 INFO]: [MoonriseCommon] Paper is using 3 worker threads, 1 I/O threads
[19:12:13 INFO]: [ChunkTaskScheduler] Chunk system is using population gen parallelism: true
[19:12:13 INFO]: Default game type: SURVIVAL
[19:12:13 INFO]: Generating keypair
[19:12:13 INFO]: Starting Minecraft server on *:25565
[19:12:13 INFO]: Using default channel type
[19:12:13 INFO]: Paper: Using Java compression from Velocity.
[19:12:13 INFO]: Paper: Using Java cipher from Velocity.
[19:12:13 INFO]: [GammaX-test-modify] Loading server plugin GammaX-test-modify v1.0.0
[19:12:13 INFO]: Server permissions file permissions.yml is empty, ignoring it
[19:12:13 INFO]: Preparing level "world"
[19:12:14 INFO]: Preparing start region for dimension minecraft:overworld
[19:12:14 INFO]: Preparing spawn area: 0%
[19:12:14 INFO]: Preparing spawn area: 51%
[19:12:14 INFO]: Time elapsed: 704 ms
[19:12:14 INFO]: Preparing start region for dimension minecraft:the_nether
[19:12:14 INFO]: Preparing spawn area: 0%
[19:12:15 INFO]: Time elapsed: 130 ms
[19:12:15 INFO]: Preparing start region for dimension minecraft:the_end
[19:12:15 INFO]: Preparing spawn area: 0%
[19:12:15 INFO]: Time elapsed: 119 ms
[19:12:15 INFO]: [GammaX-test-modify] Enabling GammaX-test-modify v1.0.0
[19:12:15 INFO]: [GammaX-test-modify] RUN TEST:
[19:12:15 INFO]: [GammaX-test-modify] not casted
[19:12:15 INFO]: [GammaX-test-modify] fields:
[19:12:15 INFO]: [GammaX-test-modify] declared fields:
[19:12:15 INFO]: [GammaX-test-modify] serialVersionUID
[19:12:15 INFO]: [GammaX-test-modify] random
[19:12:15 INFO]: [GammaX-test-modify] epsilon
[19:12:15 INFO]: [GammaX-test-modify] x
[19:12:15 INFO]: [GammaX-test-modify] y
[19:12:15 INFO]: [GammaX-test-modify] z
[19:12:15 INFO]: [GammaX-test-modify] get declared methods:
[19:12:15 INFO]: [GammaX-test-modify] equals
[19:12:15 INFO]: [GammaX-test-modify] length
[19:12:15 INFO]: [GammaX-test-modify] toString
[19:12:15 INFO]: [GammaX-test-modify] hashCode
[19:12:15 INFO]: [GammaX-test-modify] clone
[19:12:15 INFO]: [GammaX-test-modify] clone
[19:12:15 INFO]: [GammaX-test-modify] copy
[19:12:15 INFO]: [GammaX-test-modify] add
[19:12:15 INFO]: [GammaX-test-modify] dot
[19:12:15 INFO]: [GammaX-test-modify] distance
[19:12:15 INFO]: [GammaX-test-modify] multiply
[19:12:15 INFO]: [GammaX-test-modify] multiply
[19:12:15 INFO]: [GammaX-test-modify] multiply
[19:12:15 INFO]: [GammaX-test-modify] multiply
[19:12:15 INFO]: [GammaX-test-modify] zero
[19:12:15 INFO]: [GammaX-test-modify] normalize
[19:12:15 INFO]: [GammaX-test-modify] subtract
[19:12:15 INFO]: [GammaX-test-modify] isZero
[19:12:15 INFO]: [GammaX-test-modify] divide
[19:12:15 INFO]: [GammaX-test-modify] getMaximum
[19:12:15 INFO]: [GammaX-test-modify] getMinimum
[19:12:15 INFO]: [GammaX-test-modify] isNormalized
[19:12:15 INFO]: [GammaX-test-modify] lengthSquared
[19:12:15 INFO]: [GammaX-test-modify] deserialize
[19:12:15 INFO]: [GammaX-test-modify] serialize
[19:12:15 INFO]: [GammaX-test-modify] getX
[19:12:15 INFO]: [GammaX-test-modify] getY
[19:12:15 INFO]: [GammaX-test-modify] getZ
[19:12:15 INFO]: [GammaX-test-modify] toVector3d
[19:12:15 INFO]: [GammaX-test-modify] angle
[19:12:15 INFO]: [GammaX-test-modify] getRandom
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] fromJOML
[19:12:15 INFO]: [GammaX-test-modify] getEpsilon
[19:12:15 INFO]: [GammaX-test-modify] getBlockZ
[19:12:15 INFO]: [GammaX-test-modify] setZ
[19:12:15 INFO]: [GammaX-test-modify] setZ
[19:12:15 INFO]: [GammaX-test-modify] setZ
[19:12:15 INFO]: [GammaX-test-modify] getBlockX
[19:12:15 INFO]: [GammaX-test-modify] isInSphere
[19:12:15 INFO]: [GammaX-test-modify] isInAABB
[19:12:15 INFO]: [GammaX-test-modify] getBlockY
[19:12:15 INFO]: [GammaX-test-modify] toLocation
[19:12:15 INFO]: [GammaX-test-modify] toLocation
[19:12:15 INFO]: [GammaX-test-modify] setY
[19:12:15 INFO]: [GammaX-test-modify] setY
[19:12:15 INFO]: [GammaX-test-modify] setY
[19:12:15 INFO]: [GammaX-test-modify] toVector3i
[19:12:15 INFO]: [GammaX-test-modify] toVector3i
[19:12:15 INFO]: [GammaX-test-modify] midpoint
[19:12:15 INFO]: [GammaX-test-modify] setX
[19:12:15 INFO]: [GammaX-test-modify] setX
[19:12:15 INFO]: [GammaX-test-modify] setX
[19:12:15 INFO]: [GammaX-test-modify] toVector3f
[19:12:15 INFO]: [GammaX-test-modify] rotateAroundY
[19:12:15 INFO]: [GammaX-test-modify] distanceSquared
[19:12:15 INFO]: [GammaX-test-modify] crossProduct
[19:12:15 INFO]: [GammaX-test-modify] checkFinite
[19:12:15 INFO]: [GammaX-test-modify] getCrossProduct
[19:12:15 INFO]: [GammaX-test-modify] rotateAroundAxis
[19:12:15 INFO]: [GammaX-test-modify] rotateAroundX
[19:12:15 INFO]: [GammaX-test-modify] normalizeZeros
[19:12:15 INFO]: [GammaX-test-modify] rotateAroundZ
[19:12:15 INFO]: [GammaX-test-modify] toBlockVector
[19:12:15 INFO]: [GammaX-test-modify] rotateAroundNonUnitAxis
[19:12:15 INFO]: [GammaX-test-modify] getMidpoint
[19:12:15 INFO]: [spark] Starting background profiler...
[19:12:15 INFO]: [spark] The async-profiler engine is not supported for your os/arch (windows11/amd64), so the built-in Java engine will be used instead.
[19:12:15 INFO]: Done preparing level "world" (1.596s)
[19:12:15 INFO]: Running delayed init tasks
[19:12:15 INFO]: Done (9.036s)! For help, type "help"
>
```