package timdev.timdev.controller;

import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import timdev.timdev.dto.InspectionModelForm;
import timdev.timdev.service.ModelService;

@Controller
@RequestMapping("/inspection/models")
public class InspectionModelController {

    private final ModelService modelService;

    public InspectionModelController(ModelService modelService) {
        this.modelService = modelService;
    }

    @GetMapping
    public String list(Model model) {
        if (!model.containsAttribute("modelForm")) {
            model.addAttribute("modelForm", new InspectionModelForm());
        }
        addModels(model);
        return "inspections/models";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        return modelService.findById(id).map(vehicleModel -> {
            model.addAttribute("modelForm", InspectionModelForm.from(vehicleModel));
            addModels(model);
            return "inspections/models";
        }).orElseGet(() -> {
            redirectAttributes.addFlashAttribute("error", "Model not found.");
            return "redirect:/inspection/models";
        });
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("modelForm") InspectionModelForm form,
                       BindingResult result,
                       Model model,
                       RedirectAttributes redirectAttributes) {
        String normalizedCode = form.getCode() == null ? null : form.getCode().trim().toUpperCase();
        form.setCode(normalizedCode);

        boolean duplicateCode = normalizedCode != null && modelService.existsByCode(normalizedCode);
        if (duplicateCode && (form.getId() == null || modelService.findById(form.getId())
                .map(existing -> !existing.getCode().equalsIgnoreCase(normalizedCode)).orElse(true))) {
            result.rejectValue("code", "duplicate", "Model code already exists.");
        }
        if (result.hasErrors()) {
            addModels(model);
            return "inspections/models";
        }

        timdev.timdev.entity.Model vehicleModel = form.getId() == null
                ? new timdev.timdev.entity.Model()
                : modelService.findById(form.getId()).orElseThrow(() -> new IllegalArgumentException("Model not found."));
        vehicleModel.setCode(normalizedCode);
        vehicleModel.setName(form.getName().trim());
        modelService.save(vehicleModel);

        redirectAttributes.addFlashAttribute("success",
                form.getId() == null ? "Model created successfully." : "Model updated successfully.");
        return "redirect:/inspection/models";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            if (modelService.findById(id).isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Model not found.");
                return "redirect:/inspection/models";
            }
            modelService.deleteById(id);
            redirectAttributes.addFlashAttribute("success", "Model deleted successfully.");
        } catch (DataIntegrityViolationException exception) {
            redirectAttributes.addFlashAttribute("error", "This model is currently assigned to one or more trucks and cannot be deleted.");
        } catch (NoSuchElementException exception) {
            redirectAttributes.addFlashAttribute("error", "Model not found.");
        }
        return "redirect:/inspection/models";
    }

    private void addModels(Model model) {
        List<timdev.timdev.entity.Model> models = modelService.getAll().stream()
                .sorted(Comparator.comparing(timdev.timdev.entity.Model::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        model.addAttribute("models", models);
    }
}
