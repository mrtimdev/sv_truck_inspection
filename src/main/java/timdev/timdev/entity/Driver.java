package timdev.timdev.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "drivers")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Driver {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "First name is required")
    @Column(nullable = false)
    private String firstName;

    @NotBlank(message = "Last name is required")
    @Column(nullable = false)
    private String lastName;


    // @NotBlank(message = "Native name is required")
    @Column(nullable = true)
    private String nativeName;


    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id", referencedColumnName = "id", nullable = true, unique = true)
    @JsonIgnoreProperties("driver")
    private Truck truck;


    public Truck getTruck() {
        return truck;
    }
    public void setTruck(Truck truck) {
        this.truck = truck;
    }
    public String getNativeName() {
        return nativeName;
    }
    public void setNativeName(String nativeName) {
        this.nativeName = nativeName;
    }

    @NotBlank(message = "Phone number is required")
    @Column(nullable = false, unique = true)
    private String phone;


    @jakarta.validation.constraints.Pattern(regexp = "@?[A-Za-z][A-Za-z0-9_]{0,31}|", message = "Enter a valid Telegram username")
    private String telegramUsername;

    public String getTelegramUsername() { return telegramUsername; }
    public void setTelegramUsername(String username) { this.telegramUsername = username; }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getFullName()
    {
        return this.firstName + ' ' + this.lastName;
    }

    // Utility methods
    @Override
    public String toString() {
        return "Driver{" +
               "id=" + id +
               ", firstName='" + firstName + '\'' +
               ", lastName='" + lastName + '\'' +
               ", phone='" + phone + '\'' +
               '}';
    }
}