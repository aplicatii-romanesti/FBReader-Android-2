LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)

LOCAL_MODULE                  := LineBreak-v2
LOCAL_CFLAGS                  := -Wall -Wextra -fvisibility=hidden
LOCAL_CPPFLAGS                := -std=c++17 -Werror=vla -fvisibility=hidden
LOCAL_LDFLAGS                 := -Wl,--exclude-libs,ALL
LOCAL_SRC_FILES               := LineBreak/LineBreaker.cpp LineBreak/liblinebreak-2.0/linebreak.c LineBreak/liblinebreak-2.0/linebreakdata.c LineBreak/liblinebreak-2.0/linebreakdef.c

include $(BUILD_SHARED_LIBRARY)
