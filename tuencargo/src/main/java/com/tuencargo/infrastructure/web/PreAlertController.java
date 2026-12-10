package com.tuencargo.infrastructure.web;

import com.tuencargo.application.ports.in.PreAlertUseCase;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.PreAlertCarrier;
import com.tuencargo.infrastructure.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/prealerts")
public class PreAlertController {

    private final PreAlertUseCase preAlerts;

    public PreAlertController(PreAlertUseCase preAlerts) {
        this.preAlerts = preAlerts;
    }

    @ModelAttribute("carriers")
    public PreAlertCarrier[] carriers() {
        return PreAlertCarrier.values();
    }

    @GetMapping
    public String list(Model model, @AuthenticationPrincipal AuthenticatedUser user) {
        model.addAttribute("preAlerts", preAlerts.listByUser(user.id()));
        return "prealerts/list";
    }

    @GetMapping("/new")
    public String form(Model model) {
        model.addAttribute("form", new PreAlertForm());
        return "prealerts/form";
    }

    @PostMapping
    public String register(@AuthenticationPrincipal AuthenticatedUser user,
                           @Valid @ModelAttribute("form") PreAlertForm form,
                           BindingResult binding, RedirectAttributes flash) {
        if (binding.hasErrors()) {
            return "prealerts/form";
        }
        try {
            PreAlert created = preAlerts.register(user.id(), form.toCommand());
            flash.addFlashAttribute("ok",
                    "Pre-alerta " + created.trackingNumber() + " registrada");
            return "redirect:/prealerts";
        } catch (DomainException ex) {
            binding.reject("prealerta", ex.getMessage());
            return "prealerts/form";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model,
                         @AuthenticationPrincipal AuthenticatedUser user) {
        model.addAttribute("preAlert", preAlerts.get(id, user.id()));
        return "prealerts/detail";
    }
}
