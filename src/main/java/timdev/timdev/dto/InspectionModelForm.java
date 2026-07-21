package timdev.timdev.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import timdev.timdev.entity.Model;

public class InspectionModelForm {

    private Long id;

    @NotBlank(message = "Model code is required")
    @Size(max = 50, message = "Model code must not exceed 50 characters")
    private String code;

    @NotBlank(message = "Model name is required")
    @Size(max = 150, message = "Model name must not exceed 150 characters")
    private String name;

    public static InspectionModelForm from(Model model) {
        InspectionModelForm form = new InspectionModelForm();
        form.setId(model.getId());
        form.setCode(model.getCode());
        form.setName(model.getName());
        return form;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
