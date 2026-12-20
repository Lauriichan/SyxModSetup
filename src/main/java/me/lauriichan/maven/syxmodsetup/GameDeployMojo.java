/*
 * Copyright 2026 Lauriichan Licensed under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0 Unless required by applicable law
 * or agreed to in writing, software distributed under the License is
 * distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package me.lauriichan.maven.syxmodsetup;

import static me.lauriichan.maven.syxmodsetup.PluginConstant.*;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.math.BigInteger;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import javax.inject.Inject;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import javax.tools.JavaFileObject.Kind;

import org.apache.maven.RepositoryUtils;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.DefaultDependencyResolutionRequest;
import org.apache.maven.project.DependencyResolutionException;
import org.apache.maven.project.DependencyResolutionResult;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.ProjectDependenciesResolver;
import org.codehaus.plexus.util.FileUtils;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;

import me.lauriichan.maven.syxmodsetup.steam.SteamApi;
import me.lauriichan.maven.syxmodsetup.steam.SteamErrorResult;
import me.lauriichan.maven.syxmodsetup.steam.SteamNative;
import me.lauriichan.maven.syxmodsetup.steam.SteamApi.SteamException;
import me.lauriichan.maven.syxmodsetup.steam.SteamApi.WorkshopItemCreationResult;
import me.lauriichan.maven.syxmodsetup.steam.SteamApi.WorkshopItemUpdateResult;
import me.lauriichan.maven.syxmodsetup.steam.SteamApi.WorkshopUpdate;
import me.lauriichan.songsofsyx.mixin.api.IMixinActivator;
import me.lauriichan.songsofsyx.mixin.api.ModManifestAttributes;

@Mojo(name = "game-deploy", defaultPhase = LifecyclePhase.PACKAGE, threadSafe = true, requiresDependencyResolution = ResolutionScope.COMPILE)
public class GameDeployMojo extends AbstractMojo {

    public static class GameVersion {

        @Parameter(defaultValue = "71", required = false)
        public int major = 71;
        @Parameter(defaultValue = "-1", required = false)
        public int minor = -1;

        @Parameter(defaultValue = "false", required = false)
        public boolean includeMinor = false;

        @Parameter(alias = "gameJar", required = false)
        public File gameJarFile;

        @Parameter(defaultValue = "false", required = false)
        public boolean extractVersionFromGame = false;

        @Parameter(defaultValue = "false", required = false)
        public boolean detectFromSteam = false;

    }

    public static class SteamInfo {

        @Parameter(defaultValue = "0", required = false)
        public BigInteger fileId = BigInteger.ZERO;

        @Parameter(alias = "username", required = true)
        public String userName;

        @Parameter(property = "syxmixinloader.gamedeploy.generate-new-id", defaultValue = "false", required = true)
        public boolean generateNewId = false;

    }

    @Parameter(defaultValue = "${session}", required = true, readonly = true)
    private MavenSession session;

    @Parameter(defaultValue = "${mojoExecution}", required = true, readonly = true)
    private MojoExecution execution;

    @Parameter(defaultValue = "${project}", required = true, readonly = true)
    private MavenProject project;

    @Parameter(defaultValue = "${reactorProjects}", required = true, readonly = true)
    private List<MavenProject> reactorProjects;

    @Parameter(required = false)
    private File gameDataDirectory;

    @Parameter(defaultValue = "${project.build.directory}/modDistribution", required = true)
    private File distributionDirectory;

    @Parameter(defaultValue = "${project.build.directory}/songsofsyx", required = true)
    private File gamePropertiesDirectory;

    @Parameter(defaultValue = "${project.build.directory}/steamPublish", required = true)
    private File steamPublishDirectory;

    @Parameter
    private GameVersion gameVersion = new GameVersion();

    @Parameter
    private SteamInfo steam = new SteamInfo();

    @Parameter(defaultValue = "${project.name}", required = true)
    private String modName;

    @Parameter(defaultValue = "true", required = true)
    private boolean versionizedLibraries = true;

    @Parameter(alias = "distributeJar", defaultValue = "true", required = true)
    private boolean includeJarInDistribution = true;
    @Parameter(alias = "distributeLibraries", defaultValue = "true", required = true)
    private boolean includeLibraries = true;

    @Parameter(defaultValue = "false", required = true)
    private boolean generateLibraryLoadingJar = false;

    @Parameter(property = "syxmixinloader.gamedeploy.build.skip")
    private boolean skipBuild = false;
    @Parameter(property = "syxmixinloader.gamedeploy.deploy.skip")
    private boolean skipDeploy = false;
    @Parameter(property = "syxmixinloader.gamedeploy.publish.skip")
    private boolean skipPublish = true;

    @Inject
    private ProjectDependenciesResolver dependencyResolver;

    private WeakReference<SteamApi> apiRef;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        project.setContextValue("SyxGameDeploy_DistributeJar", includeJarInDistribution);
        project.setContextValue("SyxGameDeploy_DistributeLibraries", includeLibraries);
        if (!isLastWithThisMojo()) {
            return;
        }
        try (SteamNative steamNative = new SteamNative()) {
            execute0(steamNative);
        }
    }

    private boolean steamAvailable(SteamNative steamNative) {
        return steamApi(steamNative) != null;
    }

    private SteamApi steamApi(SteamNative steamNative) {
        if (apiRef != null) {
            SteamApi api = apiRef.get();
            if (api != null) {
                return api;
            }
        }
        if (!steamNative.isOpen()) {
            return null;
        }
        try {
            SteamApi api = steamNative.newApi(STEAM_APP_ID);
            apiRef = new WeakReference<>(api);
            return api;
        } catch (SteamException exp) {
            getLog().error("Failed to initialize SteamAPI", exp);
            steamNative.close();
            return null;
        }
    }

    private void execute0(SteamNative steamNative) throws MojoExecutionException, MojoFailureException {
        if (skipBuild) {
            getLog().info("Skipping the mod distribution build process.");
            if (!skipDeploy) {
                getLog().warn("Build is skipped while deploy isn't, can't deploy without build.");
            }
            return;
        }

        if ((gameDataDirectory == null || !gameDataDirectory.isDirectory()) && !skipDeploy) {
            skipDeploy = true;
            getLog().warn("Deploy will be skipped as the Game Data Directory is not set or doesn't exist.");
        }

        if (!gamePropertiesDirectory.isDirectory()) {
            throw new MojoFailureException("Can not build or deploy game without existence of the Game Properties Directory.");
        }

        if (distributionDirectory.exists()) {
            try {
                FileUtils.cleanDirectory(distributionDirectory);
            } catch (IOException e) {
                throw new MojoFailureException("Failed to clear Distribution Directory.", e);
            }
        } else {
            distributionDirectory.mkdirs();
        }

        int major = -1, minor = -1;
        if (gameVersion.detectFromSteam && steamAvailable(steamNative)) {
            SteamApi api = steamApi(steamNative);
            String installPath = api.appInstallDir().orElse(null);
            if (installPath != null) {
                File gameJar = new File(installPath, "SongsOfSyx.jar");
                if (gameJar.isFile()) {
                    try {
                        long version = loadFromJar(gameJar);
                        if (version != 0) {
                            major = (int) ((version >> 32) & 0xFFFFFFFF);
                            minor = (int) (version & 0xFFFFFFFF);
                        }
                    } catch (Throwable thrw) {
                        getLog().error(
                            "Failed to extract version from Steam game jar, falling back to provided game jar or provided version", thrw);
                    }
                }
            }
        }
        if (major == -1 && gameVersion.extractVersionFromGame) {
            File gameJar = gameVersion.gameJarFile;
            if (gameJar != null && gameJar.isFile()) {
                try {
                    long version = loadFromJar(gameJar);
                    if (version != 0) {
                        major = (int) ((version >> 32) & 0xFFFFFFFF);
                        minor = (int) (version & 0xFFFFFFFF);
                    }
                } catch (Throwable thrw) {
                    getLog().error("Failed to extract version from game jar, falling back to provided major and minor version.", thrw);
                }
            } else {
                getLog().error("Game jar doesn't exist, falling back to provided version.");
            }
        }
        boolean includeMinor = gameVersion.includeMinor;
        if (major == -1) {
            major = gameVersion.major;
            minor = gameVersion.minor;
            if (major < 1) {
                throw new MojoFailureException("Game major version has to be positive.");
            }
            if (includeMinor) {
                if (minor < 1) {
                    getLog().warn("Won't use minor version as it is not positive");
                    includeMinor = false;
                } else if (major < 71 && minor < 81) {
                    getLog().warn("Can not use minor version matching for version %s.%s as support for it was only added in 71.81");
                    includeMinor = false;
                }
            }
        }

        File versionFolder = new File(distributionDirectory, includeMinor ? "V%s_%s".formatted(major, minor) : "V%s".formatted(major));
        File librariesFolder = new File(versionizedLibraries ? versionFolder : distributionDirectory, "libraries");
        File scriptFolder = new File(versionFolder, "script");

        File srcFile, targetFile;
        HashMap<String, Artifact> map = new HashMap<>();
        for (MavenProject project : reactorProjects) {
            if (!"jar".equals(project.getPackaging())) {
                continue;
            }
            Object ctxValue = project.getContextValue("SyxGameDeploy_DistributeJar");
            if (ctxValue == null || !(ctxValue instanceof Boolean ctxBool1) || !ctxBool1) {
                continue;
            }

            srcFile = project.getArtifact().getFile();
            targetFile = new File(scriptFolder, srcFile.getName());
            try {
                ProjectHelper.copy(srcFile, targetFile);
                getLog().info("Installing artifact jar '%s'".formatted(project.getId()));
            } catch (IOException e) {
                getLog().error("Failed to copy artifact jar '%s' to '%s'".formatted(srcFile.getPath(), targetFile.getPath()), e);
                continue;
            }
            ctxValue = project.getContextValue("SyxGameDeploy_DistributeLibraries");
            if (ctxValue != null && (ctxValue instanceof Boolean ctxBool2) && ctxBool2) {
                DefaultDependencyResolutionRequest request = new DefaultDependencyResolutionRequest(project,
                    session.getRepositorySession());
                request.setResolutionFilter(DependencyFilterUtils.classpathFilter(JavaScopes.RUNTIME));
                DependencyResolutionResult result;
                try {
                    result = dependencyResolver.resolve(request);
                } catch (DependencyResolutionException e) {
                    throw new MojoExecutionException("Failed to resolve dependencies for project '%s'".formatted(project.getId()));
                }
                String key;
                Artifact artifact, otherArtifact;
                for (Dependency dependency : result.getResolvedDependencies()) {
                    artifact = RepositoryUtils.toArtifact(dependency.getArtifact());
                    if (artifact.getFile() == null || !"jar".equals(artifact.getType())) {
                        continue;
                    }
                    key = artifact.getGroupId() + ':' + artifact.getArtifactId();
                    otherArtifact = map.get(key);
                    if (otherArtifact != null) {
                        ComparableVersion current = new ComparableVersion(artifact.getVersion()),
                            other = new ComparableVersion(otherArtifact.getVersion());
                        if (current.compareTo(other) <= 0) {
                            continue;
                        }
                        getLog().info("Overwriting library '%s' as project '%s' requires a higher version than %s"
                            .formatted(artifact.getId(), project.getId(), otherArtifact.getVersion()));
                    } else {
                        getLog().info("Adding library '%s' for project '%s'".formatted(artifact.getId(), project.getId()));
                    }
                    map.put(key, artifact);
                }
            }
        }
        try {
            ProjectHelper.copy(gamePropertiesDirectory, distributionDirectory);
        } catch (IOException e) {
            throw new MojoFailureException("Failed to copy game property files from '%s' into distribution directory '%s'"
                .formatted(gamePropertiesDirectory.getPath(), distributionDirectory.getPath()));
        }

        if (!map.isEmpty()) {
            for (Artifact libraryArtifact : map.values()) {
                srcFile = libraryArtifact.getFile();
                targetFile = new File(librariesFolder, srcFile.getName());
                getLog().info("Installing library jar '%s'".formatted(libraryArtifact.getId()));
                try {
                    ProjectHelper.copy(srcFile, targetFile);
                } catch (IOException e) {
                    getLog().error("Failed to copy library jar '%s' to '%s'".formatted(srcFile.getPath(), targetFile.getPath()), e);
                }
            }
            if (generateLibraryLoadingJar) {
                AtomicReference<String> generatedClass = new AtomicReference<>();
                try {
                    String packageName = (project.getGroupId() + '.' + project.getArtifactId()).toLowerCase().replaceAll("[^a-z0-9.]", "_");
                    SimpleJavaFileObject sourceFile = new SimpleJavaFileObject(
                        URI.create("string:///" + packageName.replace('.', '/') + "/ModLibraryLoader.java"), JavaFileObject.Kind.SOURCE) {
                        @Override
                        public CharSequence getCharContent(boolean ignoreEncodingErrors) throws IOException {
                            String classContent = ExpressionEvaluator.parseTemplate("/templates/ModLibraryLoader.java.template",
                                GameDeployMojo.class,
                                ExpressionEvaluator.parseVariables("PACKAGE", packageName, "VERSIONIZED_LIBRARIES", versionizedLibraries));
                            generatedClass.set(classContent);
                            return classContent;
                        }
                    };
                    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
                    DiagnosticCollector<JavaFileObject> collector = new DiagnosticCollector<>();
                    ByteArrayOutputStream classOutput = new ByteArrayOutputStream();
                    try (StandardJavaFileManager standardFM = compiler.getStandardFileManager(collector, null, StandardCharsets.UTF_8)) {
                        JavaFileManager forwardedFM = new ForwardingJavaFileManager<>(standardFM) {
                            @Override
                            public JavaFileObject getJavaFileForOutput(Location location, String className, Kind kind, FileObject sibling)
                                throws IOException {
                                return new SimpleJavaFileObject(URI.create("mem:///" + className.replace('.', '/') + kind.extension),
                                    kind) {
                                    @Override
                                    public OutputStream openOutputStream() throws IOException {
                                        return classOutput;
                                    }
                                };
                            }
                        };

                        Boolean commpilerResult = compiler.getTask(null, forwardedFM, collector,
                            List.of("-cp",
                                Path.of(IMixinActivator.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
                                "-proc:none"),
                            null, List.of(sourceFile)).call();
                        if (Boolean.FALSE.equals(commpilerResult)) {
                            StringBuilder errBuilder = new StringBuilder("ModLibraryLoader compilation failed:\n");
                            for (Diagnostic<?> diagnostic : collector.getDiagnostics()) {
                                errBuilder.append("  ").append(diagnostic.getMessage(null)).append('\n');
                            }
                            throw new IllegalStateException(errBuilder.toString());
                        }
                    }

                    File file = new File(scriptFolder, project.getArtifactId() + "-libraryloader.jar");
                    Manifest manifest = new Manifest();
                    Attributes attributes = manifest.getMainAttributes();
                    attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
                    String classPath = packageName + ".ModLibraryLoader";
                    attributes.putValue(ModManifestAttributes.MIXIN_ACTIVATOR, classPath);
                    try (JarOutputStream jarOut = new JarOutputStream(new FileOutputStream(file), manifest)) {
                        jarOut.putNextEntry(new JarEntry(classPath.replace('.', '/') + ".class"));
                        jarOut.write(classOutput.toByteArray());
                        jarOut.closeEntry();
                    }
                    getLog().info("Generated library loader jar at '%s'".formatted(file.getPath()));
                } catch (Throwable thrw) {
                    if (thrw instanceof IllegalStateException ise) {
                        getLog().error("Failed to generate library loader jar:\n%s\n\nClass generated:\n %s".formatted(ise.getMessage(),
                            generatedClass.get()));
                    } else {
                        getLog().error("Failed to generate library loader jar, class generated:\n%s\n".formatted(generatedClass.get()),
                            thrw);
                    }
                }
            }
        }

        steamPublish(steamNative);
        gameDeploy();
    }

    private void gameDeploy() throws MojoFailureException {
        if (skipDeploy) {
            getLog().info("Skipping the mod distribution to game deploy process.");
            return;
        }
        File modDirectory = new File(gameDataDirectory, "mods/" + modName);
        if (!modDirectory.exists()) {
            modDirectory.mkdirs();
        } else {
            try {
                FileUtils.cleanDirectory(modDirectory);
            } catch (IOException e) {
                throw new MojoFailureException("Failed to clean deployed mod directory '%s'".formatted(modDirectory.getPath()));
            }
        }
        try {
            ProjectHelper.copy(distributionDirectory, modDirectory);
            getLog().info("Deployed mod distribution to game '%s'".formatted(modDirectory.getPath()));
        } catch (IOException e) {
            throw new MojoFailureException(
                "Failed to deploy mod directory from '%s' to '%s'".formatted(distributionDirectory.getPath(), modDirectory.getPath()));
        }
    }

    private void steamPublish(SteamNative steamNative) throws MojoFailureException {
        Path fileIdPath = project.getBasedir().toPath().resolve("PublishedFileId.txt");
        long fileId = steam.fileId.longValue();
        boolean writeFileId = true;
        if (fileId == 0 && Files.exists(fileIdPath)) {
            writeFileId = false;
            try {
                fileId = Long.parseUnsignedLong(Files.readString(project.getBasedir().toPath().resolve("PublishedFileId.txt")));
            } catch (RuntimeException | IOException exp) {
                getLog().warn("Failed to read file id from file '%s'".formatted(fileIdPath.toString()), exp);
            }
        }
        if (fileId != 0 && writeFileId) {
            try {
                Files.writeString(fileIdPath, Long.toUnsignedString(fileId), StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            } catch (IOException exp) {
                getLog().warn("Failed to write provided file id to file '%s'".formatted(fileIdPath.toString()), exp);
            }
        }
        Path distIdPath = distributionDirectory.toPath().resolve("PublishedFileId.txt");
        if (Files.exists(fileIdPath)) {
            try {
                Files.copy(fileIdPath, distIdPath, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException exp) {
                throw new MojoFailureException("Failed to copy workshop id file from '%s' to distribution directory at '%s'"
                    .formatted(fileIdPath.toString(), distIdPath.toString()), exp);
            }
        }

        if (skipPublish) {
            getLog().info("Skipping the mod distribution to steam publish process.");
            return;
        }
        SteamApi api = steamApi(steamNative);
        if (api == null) {
            getLog().warn("Skipping the mod distribution to steam publish process as Steam API is unavailable");
            return;
        }
        boolean needsTitle = false;
        if (fileId == 0) {
            if (!steam.generateNewId) {
                getLog().error(
                    "Couldn't publish to steam as no workshop file id was given and a new id was not generated as property syxmixinloader.gamedeploy.generate-new-id is false");
                return;
            }
            needsTitle = true;
            WorkshopItemCreationResult result = api.createWorkshopItem().join();
            if (result.result() != SteamErrorResult.OK) {
                getLog().error("Failed to create new workshop item (%s)".formatted(result.result()));
                return;
            }
            fileId = result.fileId();
            getLog().info("New workshop item created with id %s".formatted(Long.toUnsignedString(fileId)));
            if (result.needsToAcceptLegalAgreement()) {
                getLog().warn(
                    "You need to access the Legal Agreement of the Workshop in your Steam client in order to have the Workshop Item be visible to other on Steam.");
            }
            try {
                Files.writeString(fileIdPath, Long.toUnsignedString(fileId), StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            } catch (IOException exp) {
                throw new MojoFailureException(
                    "Failed to write created file id %s to file '%s'\nPlease manually create the file or provide the id in the pom."
                        .formatted(fileId, fileIdPath.toString()),
                    exp);
            }
            try {
                Files.copy(fileIdPath, distIdPath, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException exp) {
                throw new MojoFailureException(
                    "Failed to copy workshop id file from '%s' to distribution directory at '%s'\nPlease set title on workshop manually."
                        .formatted(fileIdPath.toString(), distIdPath.toString()),
                    exp);
            }
        }
        String uFileId = Long.toUnsignedString(fileId);
        WorkshopUpdate update = needsTitle ? api.updateWorkshopItem(fileId, modName, distributionDirectory.toPath())
            : api.updateWorkshopItem(fileId, distributionDirectory.toPath());
        double lastComplete = 0d;
        getLog().info("Uploading update for %s to workshop... 0%%".formatted(uFileId));
        while (!update.isDone()) {
            update.updateProgress();
            if (update.completion() - lastComplete >= 0.1d) {
                lastComplete = update.completion();
                getLog().info("Uploading update for %s to workshop... %s".formatted(uFileId,
                    String.format(Locale.US, "%.1f%%", lastComplete * 100d)));
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException _ignore) {
            }
        }
        WorkshopItemUpdateResult result = update.future().join();
        if (result.result() != SteamErrorResult.OK) {
            getLog().error("Failed to update workshop item %s (%s)".formatted(uFileId, result.result()));
        } else {
            getLog().info("Successfully updated workshop item %s".formatted(uFileId));
        }
    }

    private long loadFromJar(File file) throws Throwable {
        if (file == null || !file.isFile()) {
            return 0L;
        }
        try (URLClassLoader urlLoader = new URLClassLoader(new URL[] {
            file.toURI().toURL()
        })) {
            Class<?> clz = urlLoader.loadClass("game.VERSION");
            long version = 0L;
            version = (int) clz.getDeclaredField("VERSION_MAJOR").get(null);
            version = (version << 32) | (int) clz.getDeclaredField("VERSION_MINOR").get(null);
            return version;
        }
    }

    private boolean isLastWithThisMojo() {
        if (reactorProjects.size() == 1) {
            return true;
        }
        int indexOfLastMojo = -1;
        String pluginKey = execution.getPlugin().getKey();
        String goal = execution.getGoal();
        Plugin plugin;
        for (int i = 0; i < reactorProjects.size(); i++) {
            plugin = reactorProjects.get(i).getPlugin(pluginKey);
            if (plugin == null) {
                continue;
            }
            if (plugin.getExecutions().stream().anyMatch(exe -> exe.getGoals().contains(goal))) {
                indexOfLastMojo = i;
            }
        }
        return reactorProjects.indexOf(project) == indexOfLastMojo;
    }

}
