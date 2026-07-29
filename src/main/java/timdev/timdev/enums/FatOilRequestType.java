package timdev.timdev.enums;

public enum FatOilRequestType {
    FATS("បាញ់ខ្លាញ់"),
    OILS("ប្តូរប្រេង");

    private final String label;

    FatOilRequestType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
