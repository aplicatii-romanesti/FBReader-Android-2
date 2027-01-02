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

#include <android/log.h>

#include <ZLLogger.h>

void ZLLogger::println(const std::string &className, const std::string &message) const {
	// FBReader-Android-2: check registration first (empty-set fast path) and pass message directly to "%s" without copying or escaping '%' (T25 / F-OBS-02)
	if (className == DEFAULT_CLASS) {
		__android_log_print(ANDROID_LOG_WARN, "ZLLogger", "%s", message.c_str());
	} else if (!myRegisteredClasses.empty() && myRegisteredClasses.find(className) != myRegisteredClasses.end()) {
		__android_log_print(ANDROID_LOG_WARN, className.c_str(), "%s", message.c_str());
	}
}
