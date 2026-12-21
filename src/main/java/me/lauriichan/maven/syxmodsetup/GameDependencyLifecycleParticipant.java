package me.lauriichan.maven.syxmodsetup;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.MavenExecutionException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Resource;
import org.apache.maven.project.DefaultDependencyResolutionRequest;
import org.apache.maven.project.DependencyResolutionException;
import org.apache.maven.project.DependencyResolutionResult;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.ProjectDependenciesResolver;
import org.codehaus.plexus.util.DirectoryScanner;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.graph.DependencyFilter;
import org.eclipse.aether.graph.DependencyNode;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

import net.fabricmc.accesswidener.AccessWidener;
import net.fabricmc.accesswidener.AccessWidenerClassVisitor;
import net.fabricmc.accesswidener.AccessWidenerReader;

@Singleton
@Named("mixinloader-widen")
public class GameDependencyLifecycleParticipant extends AbstractMavenLifecycleParticipant {
    
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(GameDependencyLifecycleParticipant.class);
    
    @Inject
    private ProjectDependenciesResolver dependencyResolver;

    @Override
    public void afterProjectsRead(MavenSession session) throws MavenExecutionException {
        LOGGER.info("[MixinLoader] Preparing game jar dependency");
        Path defaultGameJar = GameJarSearcher.detectGameJar(session);
        for (MavenProject project : session.getProjects()) {
            if (!"jar".equals(project.getPackaging())) {
                continue;
            }
            Dependency gameDependency = project.getDependencies().stream().filter(dep -> dep.getArtifactId().equalsIgnoreCase("songsofsyx")).findFirst()
                    .orElse(null);
            Path gameJar = GameJarSearcher.chooseGameJar(session, project, gameDependency, defaultGameJar);
            if (gameJar == null) {
                LOGGER.warn("[MixinLoader] Could not determine game jar for project '%s'".formatted(project.getId()));
                continue;
            }
            LOGGER.warn("[MixinLoader] Found game jar '%s' for project '%s'".formatted(gameJar, project.getId()));
            try {
                Dependency newDependency = patchGameJar(session, project, gameDependency, gameJar);
                if (gameDependency == newDependency) {
                    project.getDependencies().remove(gameDependency);
                }
                project.getDependencies().add(0, newDependency);
                LOGGER.info("[MixinLoader] Using patched game jar '%s' for project '%s'".formatted(newDependency.getSystemPath(), project.getId()));
            } catch (Throwable exception) {
                LOGGER.warn("[MixinLoader] Failed to patch game jar '%s' for project '%s'".formatted(gameJar.toString(), project.getId()), exception);
            }
        }
    }

    private Dependency patchGameJar(MavenSession session, MavenProject project, Dependency gameDependency, Path gameJar) throws Throwable {
        Path loaderDirectory = Path.of(session.getLocalRepository().getBasedir()).resolve(".mixinloader");
        String gameVersion = readGameVersion(gameJar);
        if (gameDependency == null) {
            gameDependency = new Dependency();
            gameDependency.setGroupId("songsofsyx");
            gameDependency.setArtifactId("songsofsyx");
            gameDependency.setVersion(gameVersion);
        }
        AccessWidener widener = new AccessWidener();
        AccessWidenerReader reader = new AccessWidenerReader(widener);
        collectAccessWidenersFromProject(project, reader);
        collectAccessWidenersFromDependencies(session, project, new GameDependencyFilter(gameDependency), reader);
        String hash = AccessWidenerUtil.hash(widener);
        Path newGameJar = loaderDirectory.resolve("songsofsyx_%s-%s.jar".formatted(gameVersion, hash));
        gameDependency.setScope("system");
        gameDependency.setSystemPath(newGameJar.toAbsolutePath().toString());
        if (Files.isRegularFile(newGameJar)) {
            return gameDependency;
        }
        ProjectHelper.copy(gameJar, newGameJar);
        try (FileSystem fs = FileSystems.newFileSystem(newGameJar)) {
            Path path;
            for (String target : widener.getTargets()) {
                path = fs.getPath(target.replace('.', '/') + ".class");
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                ClassWriter writer = new ClassWriter(0);
                new ClassReader(Files.readAllBytes(path))
                    .accept(AccessWidenerClassVisitor.createClassVisitor(Opcodes.ASM9, writer, widener), 0);
                Files.write(path, writer.toByteArray(), StandardOpenOption.TRUNCATE_EXISTING);
            }
        }
        return gameDependency;
    }

    private String readGameVersion(Path gameJar) throws IOException {
        try (JarFile jar = new JarFile(gameJar.toFile())) {
            JarEntry entry = jar.getJarEntry("game/VERSION.class");
            if (entry == null) {
                return "unknown";
            }
            int[] version = {
                -1,
                -1
            };
            try (InputStream input = jar.getInputStream(entry)) {
                new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                        if ("VERSION_MAJOR".equals(name) && value instanceof Number number) {
                            version[0] = number.intValue();
                        } else if ("VERSION_MINOR".equals(name) && value instanceof Number number) {
                            version[1] = number.intValue();
                        }
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            if (version[0] <= -1 || version[1] <= -1) {
                return "unknown";
            }
            return "0.%s.%s".formatted(version[0], version[1]);
        }
    }

    private void collectAccessWidenersFromProject(MavenProject project, AccessWidenerReader reader) throws IOException {
        Path resourceDir;
        List<String> list;
        DirectoryScanner scanner;
        for (Resource projectResource : project.getResources()) {
            resourceDir = Path.of(projectResource.getDirectory());
            if (!Files.isDirectory(resourceDir)) {
                continue;
            }
            scanner = new DirectoryScanner();
            scanner.setBasedir(resourceDir.toFile());

            list = projectResource.getIncludes();
            if (list != null && !list.isEmpty()) {
                scanner.setIncludes(list.toArray(String[]::new));
            } else {
                scanner.setIncludes(new String[] {
                    "**/*.accesswidener"
                });
            }
            list = projectResource.getExcludes();
            if (list != null && !list.isEmpty()) {
                scanner.setExcludes(list.toArray(String[]::new));
            }
            scanner.scan();
            for (String path : scanner.getIncludedFiles()) {
                if (!path.endsWith(".accesswidener")) {
                    continue;
                }
                reader.read(Files.readAllBytes(resourceDir.resolve(path)));
            }
        }
    }

    private void collectAccessWidenersFromDependencies(MavenSession session, MavenProject project, DependencyFilter gameDependency,
        AccessWidenerReader reader) throws DependencyResolutionException, IOException {
        DefaultDependencyResolutionRequest request = new DefaultDependencyResolutionRequest(project, session.getRepositorySession());
        request.setResolutionFilter(
            DependencyFilterUtils.andFilter(DependencyFilterUtils.classpathFilter(JavaScopes.PROVIDED, JavaScopes.SYSTEM), gameDependency));

        DependencyResolutionResult result = dependencyResolver.resolve(request);
        Artifact artifact;
        for (var dependency : result.getDependencies()) {
            artifact = dependency.getArtifact();
            if ("jar".equals(artifact.getExtension())) {
                continue;
            }
            try (ZipFile jar = new ZipFile(artifact.getPath().toFile())) {
                var entries = jar.entries();
                ZipEntry entry;
                while (entries.hasMoreElements()) {
                    entry = entries.nextElement();
                    if (entry.isDirectory() || !entry.getName().endsWith("accesswidener")) {
                        continue;
                    }
                    try (InputStream input = jar.getInputStream(entry)) {
                        reader.read(input.readAllBytes());
                    }
                }
            }
        }
    }

    private static class GameDependencyFilter implements DependencyFilter {

        private final String groupId, artifactId;

        public GameDependencyFilter(Dependency dependency) {
            this.groupId = dependency.getGroupId();
            this.artifactId = dependency.getArtifactId();
        }

        @Override
        public boolean accept(DependencyNode node, List<DependencyNode> parents) {
            Artifact artifact = node.getArtifact();
            if (artifact == null) {
                return true;
            }
            return groupId.equals(artifact.getGroupId()) && artifactId.equals(artifact.getArtifactId());
        }

    }

}
