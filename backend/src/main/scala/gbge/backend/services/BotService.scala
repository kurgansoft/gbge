package gbge.backend.services

import gbge.shared.ai.{ActionDispatcher, BotStrategy}
import zio.{IO, UIO}

trait BotService {
  def startWithMainService(mainService: MainService): UIO[Unit]
}
