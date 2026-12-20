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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Developer;
import org.apache.maven.project.MavenProject;

public final class ProjectHelper {

    private ProjectHelper() {
        throw new UnsupportedOperationException();
    }

    public static String authorFromProject(MavenProject project) {
        List<Developer> developers = project.getDevelopers();
        if (developers == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < developers.size(); i++) {
            int charCount = 0;
            if (!builder.isEmpty()) {
                if (i + 1 == developers.size()) {
                    builder.append(" and ");
                    charCount = 5;
                } else {
                    builder.append(", ");
                    charCount = 2;
                }
            }
            Developer devel = developers.get(i);
            String name = devel.getName();
            if (name == null) {
                name = devel.getId();
            }
            if (name == null) {
                builder.delete(builder.length() - charCount, builder.length());
                continue;
            }
            builder.append(developers.get(i).getName());
        }
        if (builder.length() != 0) {
            return builder.toString();
        }
        return null;
    }

    public static void copy(File source, File target) throws IOException {
        copy(source.toPath(), target.toPath());
    }

    public static void copy(Path source, Path target) throws IOException {
        if (!Files.exists(source, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Source file or directory doesn't exist");
        }
        if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            Path parent = target.getParent();
            if (parent != null && !Files.exists(parent, LinkOption.NOFOLLOW_LINKS)) {
                Files.createDirectories(parent);
            }
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        Path path, targetPath;
        try (Stream<Path> stream = Files.walk(source)) {
            Iterator<Path> iter = stream.iterator();
            while (iter.hasNext()) {
                path = iter.next();
                targetPath = target.resolve(source.relativize(path));
                if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(targetPath);
                } else {
                    Files.copy(path, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    public static final Path resolveDependencyJar(MavenSession session, Dependency dependency) {
        if (!"jar".equals(dependency.getType())) {
            return null;
        }
        Path path;
        if ("system".equals(dependency.getScope()) && dependency.getSystemPath() != null) {
            path = Path.of(dependency.getSystemPath());
        } else {
            path = Path.of(session.getLocalRepository().getBasedir()).resolve(dependency.getGroupId().replace('.', '/'))
                .resolve(dependency.getArtifactId()).resolve(dependency.getVersion());
            String fileName = dependency.getArtifactId() + '-' + dependency.getVersion();
            if (dependency.getClassifier() != null && !dependency.getClassifier().isBlank()) {
                fileName += '-' + dependency.getClassifier();
            }
            path = path.resolve(fileName + ".jar");
        }
        return Files.isRegularFile(path) ? path : null;
    }

}
