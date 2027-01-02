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

#ifndef __ZLLOGGER_H__
#define __ZLLOGGER_H__

#include <string>
#include <set>

class ZLLogger {

public:
	static const std::string DEFAULT_CLASS;

	static ZLLogger &Instance();

private:
	static ZLLogger *ourInstance;

private:
	ZLLogger();

public:
	void registerClass(const std::string &className);
	// FBReader-Android-2: zero-allocation fast-path check for disabled native log tags (T25 / F-OBS-02)
	inline bool isRegistered(const std::string &className) const {
		if (className == DEFAULT_CLASS) {
			return true;
		}
		return !myRegisteredClasses.empty() &&
			myRegisteredClasses.find(className) != myRegisteredClasses.end();
	}
	inline bool isRegistered(const char *className) const {
		if (className == 0 || className[0] == '\0') {
			return true;
		}
		if (myRegisteredClasses.empty()) {
			return false;
		}
		return myRegisteredClasses.find(std::string(className)) != myRegisteredClasses.end();
	}
	inline void println(const char *className, const char *message) const {
		if (isRegistered(className)) {
			println(
				className != 0 ? std::string(className) : DEFAULT_CLASS,
				message != 0 ? std::string(message) : std::string()
			);
		}
	}
	void println(const std::string &className, const std::string &message) const;

private:
	std::set<std::string> myRegisteredClasses;
};

// FBReader-Android-2: evaluate messageExpr only when className is registered (T25 / F-OBS-02)
#define ZLLOG(className, messageExpr) \
	do { \
		const ZLLogger &_zlLoggerInstance = ZLLogger::Instance(); \
		if (_zlLoggerInstance.isRegistered(className)) { \
			_zlLoggerInstance.println((className), (messageExpr)); \
		} \
	} while (false)

#endif /* __ZLLOGGER_H__ */
