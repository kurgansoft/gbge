package gbge.shared

trait AbstractUniverse {
  val selectedGame: Option[Int]
  val game: Option[Game[?, ?]]
  val playersAndBots: List[Player]

  lazy val availableRoles: List[GameRole] = game match {
    case None               => List.empty
    case Some(selectedGame) =>
      val roleIds: Set[Int] =
        selectedGame.activeRoles.map(_.roleId).toSet -- playersAndBots.flatMap(
          _.role
        )
      selectedGame.activeRoles
        .filter(role => roleIds.contains(role.roleId))
  }

  def availableRolesPlusRoleOfPlayerWithId(id: Int): List[GameRole] = {
    val playersRoleId = playersAndBots.find(_.id == id).flatMap(_.role)
    game match {
      case None               => List.empty
      case Some(selectedGame) =>
        val roleIds: Set[Int] =
          selectedGame.activeRoles
            .map(_.roleId)
            .toSet -- playersAndBots.filterNot(_.id == id).flatMap(_.role)
        selectedGame.activeRoles
          .filter(role => roleIds.contains(role.roleId))
    }
  }
}
