/* Android Bionic (minSdk 36) configuration for vendored libexpat 2.11.0 (T09 / ADR-0008). */

#ifndef EXPAT_CONFIG_H
#define EXPAT_CONFIG_H 1

/* 1234 = LILENDIAN, 4321 = BIGENDIAN */
#define BYTEORDER 1234

/* Android Bionic natively provides arc4random_buf() in <stdlib.h> */
#define HAVE_ARC4RANDOM_BUF 1

#define HAVE_DLFCN_H 1
#define HAVE_FCNTL_H 1
#define HAVE_GETPAGESIZE 1
#define HAVE_INTTYPES_H 1
#define HAVE_MMAP 1
#define HAVE_STDINT_H 1
#define HAVE_STDIO_H 1
#define HAVE_STDLIB_H 1
#define HAVE_STRINGS_H 1
#define HAVE_STRING_H 1
#define HAVE_SYS_PARAM_H 1
#define HAVE_SYS_STAT_H 1
#define HAVE_SYS_TYPES_H 1
#define HAVE_UNISTD_H 1

#define PACKAGE "expat"
#define PACKAGE_BUGREPORT "https://github.com/libexpat/libexpat/issues"
#define PACKAGE_NAME "expat"
#define PACKAGE_STRING "expat 2.11.0"
#define PACKAGE_TARNAME "expat"
#define PACKAGE_URL ""
#define PACKAGE_VERSION "2.11.0"
#define STDC_HEADERS 1
#define VERSION "2.11.0"

/* Retain parse context bytes for diagnostics */
#define XML_CONTEXT_BYTES 1024

/* Enable DTD and General Entity support (required for xhtml-merged.ent + Billion Laughs accounting) */
#define XML_DTD 1
#define XML_GE 1
#define XML_NS 1

#endif /* EXPAT_CONFIG_H */
