package com.example.pclectmng.occupy.ui

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import javax.swing.SwingUtilities

/**
 * 테스트를 화면 스레드(Swing 이벤트 스레드)에서 실행한다. ImageComposeScene으로 화면을 그리는 테스트 클래스에 둔다.
 *
 *     @get:Rule val ui = OnUiThread()
 *
 * Compose Desktop에서는 노드의 위치가 바뀌면 위치 콜백을 전달하고 위치 목록을 정리하는 일(RectManager.dispatchCallbacks)이
 * 16ms 뒤 화면 스레드에 예약된다. scene을 어느 스레드에서 다루든 이 일은 화면 스레드에서 실행된다.
 * scene을 다른 스레드에서 그리면 한 장면이 16ms를 넘길 때 두 스레드에서 같은 위치 목록(RectList)을 함께 고치게 되어 목록이 어긋나고,
 * 그 뒤 scene을 닫을 때 "LayoutNode … not found in RectList"로 실패한다. 화면 스레드에서 그리면 예약된 일이 장면을 그리는 도중에 실행되지 않는다.
 *
 * 준비(@BeforeTest)와 정리(@AfterTest)도 화면 스레드에서 실행된다.
 * 테스트 하나가 끝날 때까지 화면 스레드가 비지 않으므로, 화면 스레드에 맡긴 일(SwingUtilities.invokeLater)은 테스트가 끝난 뒤에 실행되고
 * 닫은 scene의 메모리도 그때 풀린다. 화면 스레드에 맡긴 일을 기다리는 테스트(LongWorkTest)에는 쓰지 않는다.
 */
class OnUiThread : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            var failure: Throwable? = null
            SwingUtilities.invokeAndWait {
                try {
                    base.evaluate()
                } catch (e: Throwable) {
                    failure = e
                }
            }
            // 실패는 invokeAndWait에서 감싼 예외가 아니라 테스트에서 난 그대로 전달한다.
            failure?.let { throw it }
        }
    }
}
