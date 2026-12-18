package com.example.transactions.api;

import com.example.transactions.api.dto.UserDto;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mock "current user" endpoint (no authentication; any x-access-token header is ignored). */
@RestController
@RequestMapping(path = "/api/user", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "User")
public class UserController {

    private static final UserDto USER = new UserDto(
            "7c1e4f0a-3b52-4d7e-9a61-2f8d5c0b9e14",
            1735689600000L,
            "Alex",
            "Morgan",
            "ACTIVE",
            "GB29NWBK60161331926819",
            "Practice Bank",
            "60-16-13",
            "31926819",
            "221B Baker Street, London, NW1 6XE",
            "GBP");

    @GetMapping
    public UserDto me() {
        return USER;
    }
}
