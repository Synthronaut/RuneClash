package org.alter.game

import java.nio.file.Paths

object Launcher {
    @JvmStatic
    fun main(args: Array<String>) {
        if(java.lang.Boolean.getBoolean("runeclash.audit")){
            Thread.currentThread().uncaughtExceptionHandler=Thread.UncaughtExceptionHandler { _,e->
                e.printStackTrace()
                kotlin.system.exitProcess(1)
            }
        }
        val colony = java.lang.Boolean.getBoolean("colony")
        if (colony) {
            require(!java.lang.Boolean.getBoolean("runeclash") && java.lang.Boolean.getBoolean("runeclash.guest"))
        }
        val server = Server()
        server.startServer(apiProps = Paths.get("../data/api.yml"))
        server.startGame(
            filestore = Paths.get("../data", if (java.lang.Boolean.getBoolean("runeclash")) "castle-cache-v8" else "cache"),
            gameProps = Paths.get(if (colony) "../colony.yml" else "../game.yml"),
            devProps = Paths.get("../dev-settings.yml"),
        )
    }
}
