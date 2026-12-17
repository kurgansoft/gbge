package chat.shared

import chat.shared.ai.ChatBotStrategy1
import gbge.shared.GameProps
import gbge.shared.ai.BotStrategy
import zio.blocks.schema.json.JsonCodec

trait ChatGameProps extends GameProps[Speaker, ChatAction, ClientChatGame] {
  override val name: String = "Chat"
  override val urlFragment: String = "chat"

  override val actionCodec: JsonCodec[ChatAction] = ChatAction.jsonCodec
  override val gameCodec: JsonCodec[ClientChatGame] = ClientChatGame.jsonCodec

  override val botStrategies: Map[Int, BotStrategy[ClientChatGame]] =
    Map(1 -> ChatBotStrategy1)

}
