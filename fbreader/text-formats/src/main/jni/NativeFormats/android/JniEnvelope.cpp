/*
 * Copyright (C) 2011-2017 FBReader.ORG Limited <contact@fbreader.org>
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

#include <android/log.h>

#include <ZLLogger.h>

#include "JniEnvelope.h"
#include "AndroidUtil.h"

static const std::string JNI_LOGGER_CLASS = "JniLog";
static const char *JNI_LOG_TAG = "FBReaderJNI";

// aplicatii.romanesti: guard JNI calls against pending JVM exceptions to prevent ART CheckJNI aborts (T11 / F-NAT-07)
static bool checkPendingBeforeCall(JNIEnv *env, const char *context) {
	if (env == nullptr) {
		return true;
	}
	if (env->ExceptionCheck()) {
		__android_log_print(ANDROID_LOG_WARN, JNI_LOG_TAG, "Skipping JNI call '%s' because a JVM exception is already pending", context);
		return true;
	}
	return false;
}

static bool logIfExceptionPending(JNIEnv *env, const char *context) {
	if (env != nullptr && env->ExceptionCheck()) {
		__android_log_print(ANDROID_LOG_WARN, JNI_LOG_TAG, "JVM exception thrown during JNI call '%s'", context);
		return true;
	}
	return false;
}

const JavaPrimitiveType JavaPrimitiveType::Void("V");
const JavaPrimitiveType JavaPrimitiveType::Int("I");
const JavaPrimitiveType JavaPrimitiveType::Long("J");
const JavaPrimitiveType JavaPrimitiveType::Boolean("Z");

JavaType::JavaType() {
}

JavaType::~JavaType() {
}

JavaArray::JavaArray(const JavaType &base) : myBase(base) {
}

std::string JavaArray::code() const {
	return "[" + myBase.code();
}

JavaClass::JavaClass(const std::string &name) : myName(name) {
	myClass = 0;
}

JavaClass::~JavaClass() {
	if (myClass != 0) {
		JNIEnv *env = AndroidUtil::getEnv();
		if (env != nullptr) {
			env->DeleteGlobalRef(myClass);
		}
	}
}

std::string JavaClass::code() const {
	return "L" + myName + ";";
}

jclass JavaClass::j() const {
	if (myClass == 0) {
		JNIEnv *env = AndroidUtil::getEnv();
		if (checkPendingBeforeCall(env, myName.c_str())) {
			return nullptr;
		}
		jclass ref = env->FindClass(myName.c_str());
		if (logIfExceptionPending(env, myName.c_str()) || ref == nullptr) {
			if (ref != nullptr) {
				env->DeleteLocalRef(ref);
			}
			return nullptr;
		}
		myClass = (jclass)env->NewGlobalRef(ref);
		env->DeleteLocalRef(ref);
	}
	return myClass;
}

Member::Member(const JavaClass &cls) : myClass(cls) {
	//ZLLogger::Instance().registerClass(JNI_LOGGER_CLASS);
}

Member::~Member() {
}

Constructor::Constructor(const JavaClass &cls, const std::string &parameters) : Member(cls) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || checkPendingBeforeCall(env, "<init>")) {
		myId = nullptr;
		return;
	}
	myId = env->GetMethodID(clazz, "<init>", parameters.c_str());
	logIfExceptionPending(env, "<init>");
}

jobject Constructor::call(...) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || myId == nullptr || checkPendingBeforeCall(env, "<init>")) {
		return nullptr;
	}
	va_list lst;
	va_start(lst, this);
	jobject obj = env->NewObjectV(clazz, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, "<init>")) {
		if (obj != nullptr) {
			env->DeleteLocalRef(obj);
		}
		return nullptr;
	}
	return obj;
}

Field::Field(const JavaClass &cls, const std::string &name, const JavaType &type) : Member(cls), myName(name) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || checkPendingBeforeCall(env, name.c_str())) {
		myId = nullptr;
		return;
	}
	myId = env->GetFieldID(clazz, name.c_str(), type.code().c_str());
	logIfExceptionPending(env, name.c_str());
}

Field::~Field() {
}

Method::Method(const JavaClass &cls, const std::string &name, const JavaType &returnType, const std::string &parameters) : Member(cls), myName(name) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || checkPendingBeforeCall(env, name.c_str())) {
		myId = nullptr;
		return;
	}
	const std::string signature = parameters + returnType.code();
	myId = env->GetMethodID(clazz, name.c_str(), signature.c_str());
	logIfExceptionPending(env, name.c_str());
}

Method::~Method() {
}

StaticMethod::StaticMethod(const JavaClass &cls, const std::string &name, const JavaType &returnType, const std::string &parameters) : Member(cls), myName(name) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || checkPendingBeforeCall(env, name.c_str())) {
		myId = nullptr;
		return;
	}
	const std::string signature = parameters + returnType.code();
	myId = env->GetStaticMethodID(clazz, name.c_str(), signature.c_str());
	logIfExceptionPending(env, name.c_str());
}

StaticMethod::~StaticMethod() {
}

ObjectField::ObjectField(const JavaClass &cls, const std::string &name, const JavaType &type) : Field(cls, name, type) {
}

jobject ObjectField::value(jobject obj) const {
	JNIEnv *env = AndroidUtil::getEnv();
	if (obj == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "getting value of ObjectField " + myName);
	jobject val = env->GetObjectField(obj, myId);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (val != nullptr) {
			env->DeleteLocalRef(val);
		}
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "got value of ObjectField " + myName);
	return val;
}

VoidMethod::VoidMethod(const JavaClass &cls, const std::string &name, const std::string &parameters) : Method(cls, name, JavaPrimitiveType::Void, parameters) {
}

void VoidMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling VoidMethod " + myName);
	va_list lst;
	va_start(lst, base);
	env->CallVoidMethodV(base, myId, lst);
	va_end(lst);
	logIfExceptionPending(env, myName.c_str());
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished VoidMethod " + myName);
}

IntMethod::IntMethod(const JavaClass &cls, const std::string &name, const std::string &parameters) : Method(cls, name, JavaPrimitiveType::Int, parameters) {
}

jint IntMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return 0;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling IntMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jint result = env->CallIntMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		return 0;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished IntMethod " + myName);
	return result;
}

LongMethod::LongMethod(const JavaClass &cls, const std::string &name, const std::string &parameters) : Method(cls, name, JavaPrimitiveType::Long, parameters) {
}

jlong LongMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return 0;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling LongMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jlong result = env->CallLongMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		return 0;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished LongMethod " + myName);
	return result;
}

BooleanMethod::BooleanMethod(const JavaClass &cls, const std::string &name, const std::string &parameters) : Method(cls, name, JavaPrimitiveType::Boolean, parameters) {
}

jboolean BooleanMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return JNI_FALSE;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling BooleanMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jboolean result = env->CallBooleanMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		return JNI_FALSE;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished BooleanMethod " + myName);
	return result;
}

static JavaPrimitiveType FakeString("Ljava/lang/String;");

StringMethod::StringMethod(const JavaClass &cls, const std::string &name, const std::string &parameters) : Method(cls, name, FakeString, parameters) {
}

jstring StringMethod::callForJavaString(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling StringMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jstring result = (jstring)env->CallObjectMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (result != nullptr) {
			env->DeleteLocalRef(result);
		}
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished StringMethod " + myName);
	return result;
}

std::string StringMethod::callForCppString(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return std::string();
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling StringMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jstring j = (jstring)env->CallObjectMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (j != nullptr) {
			env->DeleteLocalRef(j);
		}
		return std::string();
	}
	std::string str = AndroidUtil::fromJavaString(env, j);
	if (j != 0) {
		env->DeleteLocalRef(j);
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished StringMethod " + myName);
	return str;
}

ObjectMethod::ObjectMethod(const JavaClass &cls, const std::string &name, const JavaClass &returnType, const std::string &parameters) : Method(cls, name, returnType, parameters) {
}

jobject ObjectMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling ObjectMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jobject result = env->CallObjectMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (result != nullptr) {
			env->DeleteLocalRef(result);
		}
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished ObjectMethod " + myName);
	return result;
}

ObjectArrayMethod::ObjectArrayMethod(const JavaClass &cls, const std::string &name, const JavaArray &returnType, const std::string &parameters) : Method(cls, name, returnType, parameters) {
}

jobjectArray ObjectArrayMethod::call(jobject base, ...) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (base == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling ObjectArrayMethod " + myName);
	va_list lst;
	va_start(lst, base);
	jobjectArray result = (jobjectArray)env->CallObjectMethodV(base, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (result != nullptr) {
			env->DeleteLocalRef(result);
		}
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished ObjectArrayMethod " + myName);
	return result;
}

StaticObjectMethod::StaticObjectMethod(const JavaClass &cls, const std::string &name, const JavaClass &returnType, const std::string &parameters) : StaticMethod(cls, name, returnType, parameters) {
}

jobject StaticObjectMethod::call(...) {
	JNIEnv *env = AndroidUtil::getEnv();
	jclass clazz = jClass();
	if (clazz == nullptr || myId == nullptr || checkPendingBeforeCall(env, myName.c_str())) {
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "calling StaticObjectMethod " + myName);
	va_list lst;
	va_start(lst, this);
	jobject result = env->CallStaticObjectMethodV(clazz, myId, lst);
	va_end(lst);
	if (logIfExceptionPending(env, myName.c_str())) {
		if (result != nullptr) {
			env->DeleteLocalRef(result);
		}
		return nullptr;
	}
	ZLLogger::Instance().println(JNI_LOGGER_CLASS, "finished StaticObjectMethod " + myName);
	return result;
}
