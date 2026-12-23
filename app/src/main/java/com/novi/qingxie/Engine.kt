package com.novi.qingxie

import java.io.FileDescriptor

object Engine {
    init { System.loadLibrary("qxpinyin") }
    @JvmStatic external fun nativeImOpenDecoder(sys: ByteArray, usr: ByteArray): Boolean
    @JvmStatic external fun nativeImOpenDecoderFd(fd: FileDescriptor, start: Long, len: Long, usr: ByteArray): Boolean
    @JvmStatic external fun nativeImSetMaxLens(spsLen: Int, hzLen: Int)
    @JvmStatic external fun nativeImCloseDecoder(): Boolean
    @JvmStatic external fun nativeImSearch(py: ByteArray, len: Int): Int
    @JvmStatic external fun nativeImDelSearch(pos: Int, inSpl: Boolean, clear: Boolean): Int
    @JvmStatic external fun nativeImResetSearch()
    @JvmStatic external fun nativeImAddLetter(ch: Byte): Int
    @JvmStatic external fun nativeImGetPyStr(decoded: Boolean): String
    @JvmStatic external fun nativeImGetPyStrLen(decoded: Boolean): Int
    @JvmStatic external fun nativeImGetSplStart(): IntArray
    @JvmStatic external fun nativeImGetChoice(i: Int): String
    @JvmStatic external fun nativeImChoose(i: Int): Int
    @JvmStatic external fun nativeImCancelLastChoice(): Int
    @JvmStatic external fun nativeImGetFixedLen(): Int
    @JvmStatic external fun nativeImCancelInput(): Boolean
    @JvmStatic external fun nativeImFlushCache(): Boolean
    @JvmStatic external fun nativeImGetPredictsNum(s: String): Int
    @JvmStatic external fun nativeImGetPredictItem(i: Int): String
    @JvmStatic external fun nativeSyncBegin(dict: ByteArray): Boolean
    @JvmStatic external fun nativeSyncFinish(): Boolean
    @JvmStatic external fun nativeSyncPutLemmas(s: String): Int
    @JvmStatic external fun nativeSyncGetLemmas(): String
    @JvmStatic external fun nativeSyncGetLastCount(): Int
    @JvmStatic external fun nativeSyncGetTotalCount(): Int
    @JvmStatic external fun nativeSyncClearLastGot(): Boolean
    @JvmStatic external fun nativeSyncGetCapacity(): Int
}
