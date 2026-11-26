package by.darkimpulsepoint.apigateway.dto;

public record SaveCredentialsRequest(String login, String password, Long userId) {

    @Override
    public String toString() {
        return "SaveCredentialsRequest[login=" + login + ", userId=" + userId + "]";
    }
}
