/*******************************************************************************
 * Copyright (c) 2026 Gradle Inc. and others
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 ******************************************************************************/
package org.eclipse.buildship.core.internal.workspace

import java.nio.file.Files
import java.nio.file.Paths

import spock.lang.IgnoreIf

import org.eclipse.core.resources.IProject
import org.eclipse.core.runtime.IStatus
import org.eclipse.jdt.core.JavaCore

import org.eclipse.buildship.core.SynchronizationResult
import org.eclipse.buildship.core.internal.configuration.GradleProjectNature
import org.eclipse.buildship.core.internal.test.fixtures.ProjectSynchronizationSpecification

@IgnoreIf({ os.windows }) // creating symbolic links requires extra privileges on Windows
class SynchronizingProjectInSymlinkedDirectory extends ProjectSynchronizationSpecification {

    def "Can synchronize a project whose directory is reached through a symbolic link"() {
        setup:
        File rootDir = dir('root') {
            file 'settings.gradle', "include '$include'"
            dir(projectDir) {
                file 'build.gradle', "apply plugin: 'java'"
            }
        }
        link(rootDir, linkPath, linkTarget)

        when:
        SynchronizationResult importResult = tryImportAndWait(rootDir)
        SynchronizationResult syncResult = trySynchronizeAndWait(rootDir)
        IProject project = projectAt(new File(rootDir, projectDir))

        then:
        importResult.status.isOK()
        syncResult.status.isOK()
        numOfGradleErrorMarkers == 0
        project.hasNature(GradleProjectNature.ID)
        project.hasNature(JavaCore.NATURE_ID)
        configurationManager.loadProjectConfiguration(project).buildConfiguration.rootProjectDirectory == rootDir.canonicalFile

        where:
        include       | linkPath  | linkTarget     | projectDir
        'lib_v1'      | 'lib_v1'  | 'lib'          | 'lib'
        'modules:lib' | 'modules' | 'real/modules' | 'real/modules/lib'
    }

    def "Synchronizes only the first of the projects that share a directory"() {
        setup:
        File rootDir = dir('root') {
            file 'settings.gradle', "include 'lib_v1', 'lib_v2'"
            dir 'lib'
        }
        link(rootDir, 'lib_v1', 'lib')
        link(rootDir, 'lib_v2', 'lib')

        when:
        SynchronizationResult result = tryImportAndWait(rootDir)

        then:
        result.status.severity == IStatus.WARNING
        projectAt(new File(rootDir, 'lib')).name == 'lib_v1'
        findProject('lib_v2') == null
    }

    private static void link(File rootDir, String linkPath, String target) {
        Files.createSymbolicLink(new File(rootDir, linkPath).toPath(), Paths.get(target))
    }

    private IProject projectAt(File directory) {
        allProjects().find { it.location?.toFile() == directory.canonicalFile }
    }
}
