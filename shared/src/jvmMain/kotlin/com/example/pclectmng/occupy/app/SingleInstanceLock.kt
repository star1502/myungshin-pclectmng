package com.example.pclectmng.occupy.app

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 한 사용자 계정에서 프로그램이 하나만 실행되게 붙잡는 잠금.
 *
 * 잠금 파일에 운영체제의 파일 잠금을 건다. 프로세스가 어떻게 끝나든(정상 종료, 예외, 작업 관리자의 강제 종료)
 * 운영체제가 잠금을 풀므로, 비정상 종료 뒤에 남은 파일 때문에 다시 실행하지 못하는 일은 없다. 파일은 지우지 않고 둔다.
 *
 * 잠금은 [close] 하거나 프로세스가 끝날 때까지 유지된다. 이 객체를 놓치면 GC 가 파일을 닫으면서 잠금도 풀리므로,
 * 실행하는 동안 참조를 붙잡고 있어야 한다.
 */
class SingleInstanceLock private constructor(private val file: Path, private val channel: FileChannel) : AutoCloseable {
    private val closed = AtomicBoolean(false)

    /** 잠금을 푼다. 두 번 불러도 그 사이 다시 잡은 잠금을 건드리지 않는다. */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            channel.close() // 채널을 닫으면 잠금도 풀린다
        } finally {
            heldHere.remove(file)
        }
    }

    companion object {
        /**
         * 이 프로세스가 잡고 있는 잠금 파일.
         * 같은 프로세스에서 같은 파일을 한 번 더 열면 안 된다: Linux·macOS 에서는 그 채널을 닫을 때 앞서 잡은 잠금까지 풀린다.
         */
        private val heldHere = ConcurrentHashMap.newKeySet<Path>()

        /**
         * 사용자마다 따로 쓰는 임시 폴더(Windows 는 `%TEMP%`)의 잠금 파일.
         * Linux 처럼 임시 폴더를 여러 사용자가 함께 쓰는 곳에서도 서로 막지 않도록 사용자 이름을 붙인다.
         */
        fun defaultFile(): Path =
            Path.of(System.getProperty("java.io.tmpdir"), "pclectmng-${System.getProperty("user.name")}.lock")

        /**
         * 잠금을 잡아 돌려준다. 다른 프로세스나 이 프로세스가 이미 잡고 있으면 null.
         * 잠금 파일을 만들거나 열지 못하면 예외를 던진다.
         */
        fun tryAcquire(file: Path = defaultFile()): SingleInstanceLock? {
            val key = file.toAbsolutePath().normalize()
            if (!heldHere.add(key)) return null
            var acquired: SingleInstanceLock? = null
            try {
                key.parent?.let { Files.createDirectories(it) }
                val channel = FileChannel.open(key, CREATE, WRITE)
                try {
                    if (channel.tryLock() != null) acquired = SingleInstanceLock(key, channel)
                } finally {
                    if (acquired == null) channel.close()
                }
            } finally {
                if (acquired == null) heldHere.remove(key)
            }
            return acquired
        }
    }
}
