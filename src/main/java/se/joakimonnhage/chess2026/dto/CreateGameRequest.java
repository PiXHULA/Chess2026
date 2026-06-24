package se.joakimonnhage.chess2026.dto;

import lombok.Data;

@Data
public class CreateGameRequest {
    private String whitePlayer;
    private String blackPlayer;
}

