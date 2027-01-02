package org.geometerplus.fbreader.formats;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Automated JNI-to-ProGuard drift detector (T13 / ADR-0008).
 * Parses AndroidUtil.cpp at test time and asserts every non-JDK JNI class descriptor,
 * method name, and field name looked up from native C++ is explicitly kept in root proguard.cfg.
 */
public class JniProguardSyncTest {

	private static File locateRepoRoot() {
		File dir = new File(".").getAbsoluteFile();
		for (int i = 0; i < 6 && dir != null; ++i) {
			if (new File(dir, "proguard.cfg").isFile()
				&& new File(dir, "fbreader/text-formats/src/main/jni/NativeFormats/android/AndroidUtil.cpp").isFile()) {
				return dir;
			}
			dir = dir.getParentFile();
		}
		throw new AssertionError("Could not locate repository root from " + new File(".").getAbsolutePath());
	}

	private static String stripCppComments(String source) {
		final String withoutBlock = source.replaceAll("(?s)/\\*.*?\\*/", "");
		return withoutBlock.replaceAll("(?m)//.*$", "");
	}

	@Test
	public void everyJniClassMethodAndFieldInAndroidUtilCppIsKeptInProguardCfg() throws IOException {
		final File repoRoot = locateRepoRoot();
		final String androidUtilCpp = stripCppComments(new String(
			Files.readAllBytes(new File(repoRoot, "fbreader/text-formats/src/main/jni/NativeFormats/android/AndroidUtil.cpp").toPath()),
			StandardCharsets.UTF_8
		));
		final String proguardCfg = new String(
			Files.readAllBytes(new File(repoRoot, "proguard.cfg").toPath()),
			StandardCharsets.UTF_8
		);

		// 1. Verify R8 is not disabled in proguard.cfg and no variant-specific tokens leaked in
		assertFalse("proguard.cfg must not contain -dontshrink", proguardCfg.contains("-dontshrink"));
		assertFalse("proguard.cfg must not contain -dontobfuscate", proguardCfg.contains("-dontobfuscate"));
		assertFalse("proguard.cfg must not contain -dontoptimize", proguardCfg.contains("-dontoptimize"));
		final String legacyBrandToken = "molit" + "felnic";
		assertFalse("proguard.cfg must stay white-label agnostic (no legacy brand token)",
			proguardCfg.toLowerCase().contains(legacyBrandToken));
		assertTrue("proguard.cfg must keep SourceFile,LineNumberTable for readable crash reports",
			proguardCfg.contains("SourceFile") && proguardCfg.contains("LineNumberTable"));

		// 2. Extract all non-JDK JNI class descriptors from AndroidUtil.cpp:
		//    - JavaClass AndroidUtil::Class_...("org/geometerplus/...")
		//    - Embedded descriptors inside signatures: Lorg/geometerplus/...;
		final Set<String> jniClasses = new LinkedHashSet<>();
		final Pattern classDeclPattern = Pattern.compile("JavaClass\\s+AndroidUtil::Class_\\w+\\(\"([^\"]+)\"\\)");
		final Matcher classMatcher = classDeclPattern.matcher(androidUtilCpp);
		while (classMatcher.find()) {
			final String internalName = classMatcher.group(1);
			if (!internalName.startsWith("java/")) {
				jniClasses.add(internalName.replace('/', '.'));
			}
		}
		final Pattern sigClassPattern = Pattern.compile("L(org/geometerplus/[^;]+);");
		final Matcher sigMatcher = sigClassPattern.matcher(androidUtilCpp);
		while (sigMatcher.find()) {
			jniClasses.add(sigMatcher.group(1).replace('/', '.'));
		}
		assertTrue("Expected at least 15 JNI classes in AndroidUtil.cpp, found " + jniClasses.size(),
			jniClasses.size() >= 15);

		final List<String> missingClasses = new ArrayList<>();
		for (String fqcn : jniClasses) {
			if (!proguardCfg.contains(fqcn)) {
				missingClasses.add(fqcn);
			}
		}
		assertTrue("JNI classes from AndroidUtil.cpp missing in proguard.cfg: " + missingClasses,
			missingClasses.isEmpty());

		// 3. Extract every method and field registered against non-JDK Class_* in AndroidUtil::init
		final Set<String> jniMembers = new LinkedHashSet<>();
		final Pattern memberPattern = Pattern.compile(
			"new\\s+(?:Void|Int|Long|Boolean|String|Object|ObjectArray|StaticObject)Method\\(\\s*(Class_\\w+)\\s*,\\s*\"([^\"]+)\""
				+ "|new\\s+ObjectField\\(\\s*(Class_\\w+)\\s*,\\s*\"([^\"]+)\""
		);
		final Matcher memberMatcher = memberPattern.matcher(androidUtilCpp);
		while (memberMatcher.find()) {
			final String classVar = memberMatcher.group(1) != null ? memberMatcher.group(1) : memberMatcher.group(3);
			final String memberName = memberMatcher.group(2) != null ? memberMatcher.group(2) : memberMatcher.group(4);
			if (!classVar.startsWith("Class_java_")) {
				jniMembers.add(classVar + "#" + memberName);
			}
		}
		assertTrue("Expected at least 30 non-JDK JNI members in AndroidUtil.cpp, found " + jniMembers.size(),
			jniMembers.size() >= 30);

		final List<String> missingMembers = new ArrayList<>();
		for (String entry : jniMembers) {
			final String memberName = entry.substring(entry.indexOf('#') + 1);
			if (!Pattern.compile("\\b" + Pattern.quote(memberName) + "\\b").matcher(proguardCfg).find()) {
				missingMembers.add(entry);
			}
		}
		assertTrue("JNI methods/fields from AndroidUtil.cpp missing in proguard.cfg: " + missingMembers,
			missingMembers.isEmpty());
	}
}
