/*******************************************************************************
 * Copyright (c) 2026 anaptecs GmbH and others. All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v1.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v10.html
 ******************************************************************************/
package org.eclipse.xtend.shared.ui.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.runtime.IPath;
import org.eclipse.jdt.core.IClasspathContainer;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.xtend.shared.ui.core.builder.XtendXpandNature;
import org.junit.jupiter.api.Test;

/**
 * Extensions of the project import extensions from archives on the classpath, e.g. the Xtend standard library
 * <code>org::eclipse::xtend::util::stdlib::io</code> from a Maven dependency.
 */
class ExtensionImportFromArchiveTest {
	@Test
	void extensionOfArchiveIsFoundByImport() throws Exception {
		TestWorkspace.disableAutoBuild();
		Path directory = Files.createTempDirectory("import-test");
		Path archive = TestWorkspace.createExternalArchive(directory, "stdlib.jar",
				Map.of("lib/util/Util.ext", "String hello() : \"hello\";"));
		IJavaProject project = TestWorkspace.createJavaProject("import-test",
				new String[] { JavaCore.NATURE_ID, XtendXpandNature.NATURE_ID },
				List.of(JavaCore.newLibraryEntry(org.eclipse.core.runtime.Path.fromOSString(archive.toString()), null,
						null)));
		IFile main = TestWorkspace.createFile(project.getProject(), "src/Main.ext",
				"extension lib::util::Util;\n\nString main() : hello();\n".getBytes(StandardCharsets.UTF_8));

		project.getProject().build(IncrementalProjectBuilder.FULL_BUILD, null);
		TestWorkspace.waitForJobs();

		assertEquals(List.of(), errors(main));
	}

	/**
	 * Like Maven dependencies of m2e: the archive is part of a classpath container.
	 */
	@Test
	void extensionOfArchiveInContainerIsFoundByImport() throws Exception {
		TestWorkspace.disableAutoBuild();
		Path directory = Files.createTempDirectory("import-container-test");
		Path archive = TestWorkspace.createExternalArchive(directory, "stdlib.jar",
				Map.of("lib/util/Util.ext", "String hello() : \"hello\";"));
		IPath containerPath = new org.eclipse.core.runtime.Path("org.eclipse.xtend.shared.ui.tests.CONTAINER");
		IJavaProject project = TestWorkspace.createJavaProject("import-container-test",
				new String[] { JavaCore.NATURE_ID, XtendXpandNature.NATURE_ID },
				List.of(JavaCore.newContainerEntry(containerPath)));
		setContainer(project, containerPath, JavaCore.newLibraryEntry(org.eclipse.core.runtime.Path.fromOSString(
				archive.toString()), null, null));
		IFile main = TestWorkspace.createFile(project.getProject(), "src/Main.ext",
				"extension lib::util::Util;\n\nString main() : hello();\n".getBytes(StandardCharsets.UTF_8));

		project.getProject().build(IncrementalProjectBuilder.FULL_BUILD, null);
		TestWorkspace.waitForJobs();

		assertEquals(List.of(), errors(main));
	}

	/**
	 * Like resource folders of m2e: the importing file is in a source folder that excludes all files ("**").
	 */
	@Test
	void extensionOfArchiveIsFoundFromExcludedSourceFolder() throws Exception {
		TestWorkspace.disableAutoBuild();
		Path directory = Files.createTempDirectory("import-excluded-test");
		Path archive = TestWorkspace.createExternalArchive(directory, "stdlib.jar",
				Map.of("lib/util/Util.ext", "String hello() : \"hello\";"));
		IJavaProject project = TestWorkspace.createJavaProject("import-excluded-test",
				new String[] { JavaCore.NATURE_ID, XtendXpandNature.NATURE_ID },
				List.of(JavaCore.newLibraryEntry(org.eclipse.core.runtime.Path.fromOSString(archive.toString()), null,
						null)));
		IFile main = TestWorkspace.createFile(project.getProject(), "resources/Main.ext",
				"extension lib::util::Util;\n\nString main() : hello();\n".getBytes(StandardCharsets.UTF_8));
		List<IClasspathEntry> entries = new ArrayList<>(List.of(project.getRawClasspath()));
		entries.add(0, JavaCore.newSourceEntry(project.getProject().getFolder("resources").getFullPath(),
				new IPath[] { new org.eclipse.core.runtime.Path("**") }));
		project.setRawClasspath(entries.toArray(new IClasspathEntry[0]), null);
		TestWorkspace.waitForJobs();

		project.getProject().build(IncrementalProjectBuilder.FULL_BUILD, null);
		TestWorkspace.waitForJobs();

		assertEquals(List.of(), errors(main));
	}

	/**
	 * Like a project imported before m2e resolved its Maven dependencies: the first build doesn't find the extension,
	 * as the archive isn't on the classpath yet. Once the container contains the archive, a build must find it
	 * (failed lookups were cached for the lifetime of Eclipse before).
	 */
	@Test
	void extensionOfArchiveAddedLaterIsFound() throws Exception {
		TestWorkspace.disableAutoBuild();
		Path directory = Files.createTempDirectory("import-later-test");
		Path archive = TestWorkspace.createExternalArchive(directory, "stdlib.jar",
				Map.of("lib/util/Util.ext", "String hello() : \"hello\";"));
		IPath containerPath = new org.eclipse.core.runtime.Path("org.eclipse.xtend.shared.ui.tests.LATER");
		IJavaProject project = TestWorkspace.createJavaProject("import-later-test",
				new String[] { JavaCore.NATURE_ID, XtendXpandNature.NATURE_ID },
				List.of(JavaCore.newContainerEntry(containerPath)));
		setContainer(project, containerPath);
		IFile main = TestWorkspace.createFile(project.getProject(), "src/Main.ext",
				"extension lib::util::Util;\n\nString main() : hello();\n".getBytes(StandardCharsets.UTF_8));
		project.getProject().build(IncrementalProjectBuilder.FULL_BUILD, null);
		TestWorkspace.waitForJobs();
		assertFalse(errors(main).isEmpty(), "archive not on the classpath yet");

		setContainer(project, containerPath, JavaCore.newLibraryEntry(org.eclipse.core.runtime.Path.fromOSString(
				archive.toString()), null, null));
		TestWorkspace.waitForJobs();
		project.getProject().build(IncrementalProjectBuilder.CLEAN_BUILD, null);
		project.getProject().build(IncrementalProjectBuilder.FULL_BUILD, null);
		TestWorkspace.waitForJobs();

		assertEquals(List.of(), errors(main));
	}

	private static void setContainer(final IJavaProject project, final IPath path, final IClasspathEntry... entries)
			throws Exception {
		IClasspathContainer container = new IClasspathContainer() {
			@Override
			public IClasspathEntry[] getClasspathEntries() {
				return entries;
			}

			@Override
			public String getDescription() {
				return "Test dependencies";
			}

			@Override
			public int getKind() {
				return IClasspathContainer.K_APPLICATION;
			}

			@Override
			public IPath getPath() {
				return path;
			}
		};
		JavaCore.setClasspathContainer(path, new IJavaProject[] { project }, new IClasspathContainer[] { container },
				null);
	}

	private static List<String> errors(final IFile file) throws Exception {
		List<String> errors = new ArrayList<>();
		for (IMarker marker : file.findMarkers(IMarker.PROBLEM, true, IResource.DEPTH_ZERO)) {
			if (marker.getAttribute(IMarker.SEVERITY, -1) == IMarker.SEVERITY_ERROR) {
				errors.add(marker.getAttribute(IMarker.MESSAGE, ""));
			}
		}
		return errors;
	}
}
