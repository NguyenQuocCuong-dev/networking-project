package frontend.dto;

public record RequestLoginDto(
        String type,
        String name,
        String password) {

}
