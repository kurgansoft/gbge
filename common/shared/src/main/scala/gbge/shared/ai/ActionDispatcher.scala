package gbge.shared.ai

import gbge.shared.actions.Action
import zio.IO

trait ActionDispatcher {
  def dispatchAction(action: Action): IO[Unit, Unit]
}
