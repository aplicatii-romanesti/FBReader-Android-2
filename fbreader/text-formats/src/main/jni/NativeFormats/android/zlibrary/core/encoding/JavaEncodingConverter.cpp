/*
 * Copyright (C) 2004-2017 FBReader.ORG Limited <contact@fbreader.org>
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

#include <AndroidUtil.h>
#include <JniEnvelope.h>
#include <ZLUnicodeUtil.h>

#include <JavaEncodingConverter.h>

// aplicatii.romanesti: promote cached JNI references to GlobalRefs, null-check encoding, and check exceptions (T11 / F-NAT-07)
class JavaEncodingConverter : public ZLEncodingConverter {

private:
	JavaEncodingConverter(const std::string &encoding);

public:
	~JavaEncodingConverter();
	std::string name() const;
	void convert(std::string &dst, const char *srcStart, const char *srcEnd);
	void reset();
	bool fillTable(int *map);

private:
	jobject myJavaConverter;
	int myBufferLength;
	jbyteArray myInBuffer;
	jcharArray myOutBuffer;
	jchar *myCppOutBuffer;

friend class JavaEncodingConverterProvider;
};

bool JavaEncodingConverterProvider::providesConverter(const std::string &encoding) {
	if (encoding.empty()) {
		return false;
	}
	JNIEnv *env = AndroidUtil::getEnv();
	if (env == nullptr) {
		return false;
	}
	jobject collection = AndroidUtil::StaticMethod_JavaEncodingCollection_Instance->call();
	if (collection == nullptr) {
		return false;
	}
	jstring encodingName = AndroidUtil::createJavaString(env, encoding);
	jboolean result = AndroidUtil::Method_JavaEncodingCollection_providesConverterFor->call(collection, encodingName);
	if (encodingName != nullptr) {
		env->DeleteLocalRef(encodingName);
	}
	env->DeleteLocalRef(collection);
	return result != 0;
}

shared_ptr<ZLEncodingConverter> JavaEncodingConverterProvider::createConverter(const std::string &encoding) {
	return new JavaEncodingConverter(encoding);
}

JavaEncodingConverter::JavaEncodingConverter(const std::string &encoding) :
	myJavaConverter(nullptr),
	myBufferLength(0),
	myInBuffer(nullptr),
	myOutBuffer(nullptr),
	myCppOutBuffer(nullptr) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (env == nullptr) {
		return;
	}
	jobject collection = AndroidUtil::StaticMethod_JavaEncodingCollection_Instance->call();
	if (collection == nullptr) {
		return;
	}
	jstring encodingName = AndroidUtil::createJavaString(env, encoding);
	jobject javaEncoding = AndroidUtil::Method_JavaEncodingCollection_getEncoding->call(collection, encodingName);
	if (javaEncoding != nullptr) {
		jobject localConverter = AndroidUtil::Method_Encoding_createConverter->call(javaEncoding);
		if (localConverter != nullptr) {
			myJavaConverter = env->NewGlobalRef(localConverter);
			env->DeleteLocalRef(localConverter);
		}
		env->DeleteLocalRef(javaEncoding);
	}
	if (encodingName != nullptr) {
		env->DeleteLocalRef(encodingName);
	}
	env->DeleteLocalRef(collection);

	if (myJavaConverter == nullptr) {
		return;
	}

	myBufferLength = 32768;
	jbyteArray localIn = env->NewByteArray(myBufferLength);
	jcharArray localOut = env->NewCharArray(myBufferLength);
	if (localIn != nullptr && localOut != nullptr && !env->ExceptionCheck()) {
		myInBuffer = reinterpret_cast<jbyteArray>(env->NewGlobalRef(localIn));
		myOutBuffer = reinterpret_cast<jcharArray>(env->NewGlobalRef(localOut));
		myCppOutBuffer = new jchar[myBufferLength];
	} else {
		if (env->ExceptionCheck()) {
			env->ExceptionClear();
		}
		myBufferLength = 0;
	}
	if (localIn != nullptr) {
		env->DeleteLocalRef(localIn);
	}
	if (localOut != nullptr) {
		env->DeleteLocalRef(localOut);
	}
}

JavaEncodingConverter::~JavaEncodingConverter() {
	JNIEnv *env = AndroidUtil::getEnv();
	delete[] myCppOutBuffer;
	if (env != nullptr) {
		if (myOutBuffer != nullptr) {
			env->DeleteGlobalRef(myOutBuffer);
		}
		if (myInBuffer != nullptr) {
			env->DeleteGlobalRef(myInBuffer);
		}
		if (myJavaConverter != nullptr) {
			env->DeleteGlobalRef(myJavaConverter);
		}
	}
}

std::string JavaEncodingConverter::name() const {
	JNIEnv *env = AndroidUtil::getEnv();
	if (env == nullptr || myJavaConverter == nullptr) {
		return std::string();
	}
	jstring javaName = (jstring)AndroidUtil::Field_EncodingConverter_Name->value(myJavaConverter);
	const std::string result = AndroidUtil::fromJavaString(env, javaName);
	if (javaName != nullptr) {
		env->DeleteLocalRef(javaName);
	}
	return result;
}

void JavaEncodingConverter::convert(std::string &dst, const char *srcStart, const char *srcEnd) {
	JNIEnv *env = AndroidUtil::getEnv();
	if (env == nullptr || myJavaConverter == nullptr || srcEnd <= srcStart) {
		return;
	}
	const int srcLen = static_cast<int>(srcEnd - srcStart);
	if (srcLen > myBufferLength || myInBuffer == nullptr || myOutBuffer == nullptr || myCppOutBuffer == nullptr) {
		delete[] myCppOutBuffer;
		myCppOutBuffer = nullptr;
		if (myOutBuffer != nullptr) {
			env->DeleteGlobalRef(myOutBuffer);
			myOutBuffer = nullptr;
		}
		if (myInBuffer != nullptr) {
			env->DeleteGlobalRef(myInBuffer);
			myInBuffer = nullptr;
		}
		myBufferLength = srcLen;
		jbyteArray localIn = env->NewByteArray(myBufferLength);
		jcharArray localOut = env->NewCharArray(myBufferLength);
		if (localIn == nullptr || localOut == nullptr || env->ExceptionCheck()) {
			if (env->ExceptionCheck()) {
				env->ExceptionClear();
			}
			if (localIn != nullptr) env->DeleteLocalRef(localIn);
			if (localOut != nullptr) env->DeleteLocalRef(localOut);
			myBufferLength = 0;
			return;
		}
		myInBuffer = reinterpret_cast<jbyteArray>(env->NewGlobalRef(localIn));
		myOutBuffer = reinterpret_cast<jcharArray>(env->NewGlobalRef(localOut));
		env->DeleteLocalRef(localIn);
		env->DeleteLocalRef(localOut);
		myCppOutBuffer = new jchar[myBufferLength];
	}

	env->SetByteArrayRegion(myInBuffer, 0, srcLen, reinterpret_cast<const jbyte*>(srcStart));
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		return;
	}
	const jint decodedCount = AndroidUtil::Method_EncodingConverter_convert->call(
		myJavaConverter, myInBuffer, 0, srcLen, myOutBuffer
	);
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		return;
	}
	if (decodedCount <= 0 || decodedCount > myBufferLength) {
		return;
	}
	dst.reserve(dst.length() + static_cast<std::size_t>(decodedCount) * 3);
	env->GetCharArrayRegion(myOutBuffer, 0, decodedCount, myCppOutBuffer);
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		return;
	}
	const jchar *end = myCppOutBuffer + decodedCount;
	char buffer[3];
	for (const jchar *ptr = myCppOutBuffer; ptr < end; ++ptr) {
		dst.append(buffer, ZLUnicodeUtil::ucs2ToUtf8(buffer, *ptr));
	}
}

void JavaEncodingConverter::reset() {
	if (myJavaConverter != nullptr) {
		AndroidUtil::Method_EncodingConverter_reset->call(myJavaConverter);
	}
}

bool JavaEncodingConverter::fillTable(int *map) {
	if (myJavaConverter == nullptr) {
		return false;
	}
	char in;
	std::string out;
	for (int i = 0; i < 256; ++i) {
		in = static_cast<char>(i);
		convert(out, &in, (&in)+1);
		reset();
		if (out.size() != 0) {
			ZLUnicodeUtil::Ucs4Char ch;
			ZLUnicodeUtil::firstChar(ch, out.data());
			map[i] = ch;
			out.clear();
		} else {
			map[i] = i;
		}
	}
	return true;
}
