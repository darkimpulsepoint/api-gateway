package by.darkimpulsepoint.apigateway.dto;

public record LoginRequest(String login, String password) {

    @Override
    public String toString() {
        return "LoginRequest[login=" + login + "]";
    }
}
