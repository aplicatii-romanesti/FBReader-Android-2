/*
 * Copyright (C) 2009-2017 FBReader.ORG Limited <contact@fbreader.org>
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA
 * 02110-1301, USA.
 */

#include <jni.h>

#include "liblinebreak-2.0/linebreak.h"

namespace {
void throwIllegalArgument(JNIEnv *env, const char *message) {
	jclass exClass = env->FindClass("java/lang/IllegalArgumentException");
	if (exClass != nullptr) {
		env->ThrowNew(exClass, message);
		env->DeleteLocalRef(exClass);
	}
}
}

extern "C"
JNIEXPORT void JNICALL Java_org_vimgadgets_linebreak_LineBreaker_init(JNIEnv *env, jobject thiz) {
	(void)env;
	(void)thiz;
	init_linebreak();
}

// aplicatii.romanesti: hardened JNI bounds, null-checks, JNI_ABORT release, and JNIEXPORT visibility (T10 / F-NAT-05 / F-NAT-08)
extern "C"
JNIEXPORT void JNICALL Java_org_vimgadgets_linebreak_LineBreaker_setLineBreaksForCharArray(JNIEnv *env, jobject thiz, jcharArray data, jint offset, jint length, jstring lang, jbyteArray breaks) {
	(void)thiz;
	if (data == nullptr || breaks == nullptr || offset < 0 || length < 0) {
		throwIllegalArgument(env, "Invalid null array or negative range in setLineBreaksForCharArray");
		return;
	}
	if (length == 0) {
		return;
	}
	const jsize dataLen = env->GetArrayLength(data);
	const jsize breaksLen = env->GetArrayLength(breaks);
	if (offset > dataLen - length || breaksLen < length) {
		throwIllegalArgument(env, "Array bounds exceeded in setLineBreaksForCharArray");
		return;
	}

	jchar* dataArray = env->GetCharArrayElements(data, nullptr);
	if (dataArray == nullptr) {
		return;
	}
	jbyte* breaksArray = env->GetByteArrayElements(breaks, nullptr);
	if (breaksArray == nullptr) {
		env->ReleaseCharArrayElements(data, dataArray, JNI_ABORT);
		return;
	}
	const char *langArray = nullptr;
	if (lang != nullptr) {
		langArray = env->GetStringUTFChars(lang, nullptr);
		if (langArray == nullptr) {
			env->ReleaseByteArrayElements(breaks, breaksArray, JNI_ABORT);
			env->ReleaseCharArrayElements(data, dataArray, JNI_ABORT);
			return;
		}
	}

	set_linebreaks_utf16(dataArray + offset, static_cast<size_t>(length), langArray, reinterpret_cast<char*>(breaksArray));
	const jchar* start = dataArray + offset;
	const jchar* end = start + length;
	for (const jchar* ptr = start; ptr < end; ++ptr) {
		if (*ptr == (jchar)0xAD) {
			breaksArray[ptr - start] = LINEBREAK_NOBREAK;
		}
	}

	if (langArray != nullptr) {
		env->ReleaseStringUTFChars(lang, langArray);
	}
	env->ReleaseByteArrayElements(breaks, breaksArray, 0);
	env->ReleaseCharArrayElements(data, dataArray, JNI_ABORT);
}

extern "C"
JNIEXPORT void JNICALL Java_org_vimgadgets_linebreak_LineBreaker_setLineBreaksForString(JNIEnv *env, jobject thiz, jstring data, jstring lang, jbyteArray breaks) {
	(void)thiz;
	if (data == nullptr || breaks == nullptr) {
		throwIllegalArgument(env, "Invalid null string or breaks array in setLineBreaksForString");
		return;
	}
	const jsize len = env->GetStringLength(data);
	if (len <= 0) {
		return;
	}
	const jsize breaksLen = env->GetArrayLength(breaks);
	if (breaksLen < len) {
		throwIllegalArgument(env, "Breaks array smaller than string length in setLineBreaksForString");
		return;
	}

	const jchar* dataArray = env->GetStringChars(data, nullptr);
	if (dataArray == nullptr) {
		return;
	}
	jbyte* breaksArray = env->GetByteArrayElements(breaks, nullptr);
	if (breaksArray == nullptr) {
		env->ReleaseStringChars(data, dataArray);
		return;
	}
	const char *langArray = nullptr;
	if (lang != nullptr) {
		langArray = env->GetStringUTFChars(lang, nullptr);
		if (langArray == nullptr) {
			env->ReleaseByteArrayElements(breaks, breaksArray, JNI_ABORT);
			env->ReleaseStringChars(data, dataArray);
			return;
		}
	}

	set_linebreaks_utf16(dataArray, static_cast<size_t>(len), langArray, reinterpret_cast<char*>(breaksArray));

	if (langArray != nullptr) {
		env->ReleaseStringUTFChars(lang, langArray);
	}
	env->ReleaseByteArrayElements(breaks, breaksArray, 0);
	env->ReleaseStringChars(data, dataArray);
}
