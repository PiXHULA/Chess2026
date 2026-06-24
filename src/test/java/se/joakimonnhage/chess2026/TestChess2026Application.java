package se.joakimonnhage.chess2026;

import org.springframework.boot.SpringApplication;

public class TestChess2026Application {

    public static void main(String[] args) {
        SpringApplication.from(Application::main).with(TestcontainersConfiguration.class).run(args);
    }

}
