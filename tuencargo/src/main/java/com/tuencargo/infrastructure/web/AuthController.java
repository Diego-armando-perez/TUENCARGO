package com.tuencargo.infrastructure.web;

import com.tuencargo.application.ports.in.AuthUseCase;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.infrastructure.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final AuthUseCase auth;
    private final boolean exposeVerificationLink;

    public AuthController(AuthUseCase auth,
                          @Value("${tuencargo.security.expose-verification-link:false}")
                          boolean exposeVerificationLink) {
        this.auth = auth;
        this.exposeVerificationLink = exposeVerificationLink;
    }

    @GetMapping("/login")
    public String login(@RequestParam(required = false) String error,
                        @RequestParam(required = false) String registered,
                        @RequestParam(required = false) String verified,
                        @RequestParam(required = false) String verifyError,
                        @RequestParam(required = false) String logout,
                        Authentication authentication,
                        Model model) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser) {
            return "redirect:/";
        }
        model.addAttribute("loginError", error != null);
        model.addAttribute("registered", registered != null);
        model.addAttribute("verified", verified != null);
        model.addAttribute("verifyError", verifyError != null);
        model.addAttribute("logout", logout != null);
        return "login";
    }

    @GetMapping("/register")
    public String form(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser) {
            return "redirect:/";
        }
        return "register";
    }

    @PostMapping("/register")
    public String register(@RequestParam(required = false) String fullName,
                           @RequestParam(required = false) String email,
                           @RequestParam(required = false) String password,
                           @RequestParam(required = false) String confirmPassword,
                           Model model,
                           RedirectAttributes flash) {
        model.addAttribute("fullName", fullName);
        model.addAttribute("email", email);
        if (password == null || !password.equals(confirmPassword)) {
            model.addAttribute("error", "Las contraseñas no coinciden");
            return "register";
        }
        try {
            AuthUseCase.Registration registration = auth.register(fullName, email, password);
            if (exposeVerificationLink) {
                flash.addFlashAttribute("verificationLink",
                        "/verify?token=" + registration.verificationToken());
            }
            return "redirect:/login?registered";
        } catch (DomainException ex) {
            model.addAttribute("error", ex.getMessage());
            return "register";
        }
    }

    @GetMapping("/verify")
    public String verify(@RequestParam(required = false) String token) {
        try {
            auth.verify(token);
            return "redirect:/login?verified";
        } catch (DomainException ex) {
            return "redirect:/login?verifyError";
        }
    }
}
