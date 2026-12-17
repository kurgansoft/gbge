package gbge.shared

trait AbstractUniverse {
  val selectedGame: Option[Int]
  val game: Option[Game[?, ?]]
  val playersAndBots: List[Player]

  lazy val availableRoles: Set[GameRole] = game match {
    case None               => Set.empty
    case Some(selectedGame) =>
      val roleIds: Set[Int] =
        selectedGame.activeRoles.map(_.roleId) -- playersAndBots.flatMap(_.role)
      selectedGame.activeRoles
        .filter(role => roleIds.contains(role.roleId))
        .asInstanceOf[Set[GameRole]]

  }
}
