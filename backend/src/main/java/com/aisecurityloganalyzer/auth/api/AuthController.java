package com.aisecurityloganalyzer.auth.api;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    @GetMapping("/csrf")
    ResponseEntity<CsrfResponse> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfResponse(token.getHeaderName(), token.getToken()));
    }

    @GetMapping("/me")
    CurrentUser currentUser(@AuthenticationPrincipal AccountPrincipal account) {
        return new CurrentUser(account.getUsername(), account.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(authority -> authority.substring("ROLE_".length()))
                .toList());
    }

    @GetMapping("/admin/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adminStatus() { }

    record CsrfResponse(String headerName, String token) { }

    record CurrentUser(String username, List<String> roles) { }
}
