package se.joakimonnhage.chess2026.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import se.joakimonnhage.chess2026.model.Game;
import se.joakimonnhage.chess2026.model.GameStatus;

import java.util.List;

@Repository
public interface GameRepository extends MongoRepository<Game, String> {

    List<Game> findByWhitePlayerOrBlackPlayer(String whitePlayer, String blackPlayer);

    List<Game> findByStatus(GameStatus status);
}

