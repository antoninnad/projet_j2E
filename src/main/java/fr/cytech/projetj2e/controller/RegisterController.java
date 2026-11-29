package fr.cytech.projetj2e.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import fr.cytech.projetj2e.dto.RegisterDTO;
import fr.cytech.projetj2e.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class RegisterController {

    private final UserService userService;

    @GetMapping("/register")
    public String form(Model model) {
        model.addAttribute("userDto", new RegisterDTO());
        return "register";
    }

    @PostMapping("/register")
    public String submit(@Valid @ModelAttribute("userDto") RegisterDTO dto,
                         BindingResult result,
                         RedirectAttributes redirect) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "Les mots de passe ne correspondent pas.");
        }
        if (result.hasErrors()) {
            return "register";
        }

        try {
            userService.register(dto);
        } catch (IllegalArgumentException e) {
            result.reject("registration.failed", e.getMessage());
            return "register";
        }

        redirect.addFlashAttribute(
                "success",
                "Votre demande d'inscription a bien été enregistrée. Vous pourrez vous connecter après approbation par l'administrateur de votre entreprise.");
        return "redirect:/login";
    }
}
