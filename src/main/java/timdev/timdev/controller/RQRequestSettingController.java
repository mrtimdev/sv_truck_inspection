package timdev.timdev.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.AllArgsConstructor;
import timdev.timdev.enums.RQRequestEditPeriodUnit;
import timdev.timdev.service.RQRequestEditPolicy;

@Controller
@RequestMapping("/requests/module-2/settings/request-period")
@AllArgsConstructor
public class RQRequestSettingController {

    private final RQRequestEditPolicy editPolicy;

    @GetMapping
    public String form(Model model) {
        model.addAttribute("setting", editPolicy.getSetting());
        model.addAttribute("periodUnits", RQRequestEditPeriodUnit.values());
        return "requests/module-2/settings/request-period";
    }

    @PostMapping
    public String save(@RequestParam int editDeletePeriodValue,
                       @RequestParam RQRequestEditPeriodUnit editDeletePeriodUnit,
                       RedirectAttributes redirectAttributes) {
        try {
            editPolicy.save(editDeletePeriodValue, editDeletePeriodUnit);
            redirectAttributes.addFlashAttribute("success", "Request edit/delete period updated successfully.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/requests/module-2/settings/request-period";
    }
}
