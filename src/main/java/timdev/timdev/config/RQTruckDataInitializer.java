package timdev.timdev.config;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import lombok.AllArgsConstructor;
import timdev.timdev.service.RQTruckService;

@Component
@AllArgsConstructor
public class RQTruckDataInitializer implements CommandLineRunner {

    private final RQTruckService rqTruckService;

    @Override
    public void run(String... args) {
        rqTruckService.seedTrucks(List.of(
                "4106",
                "រោងជាង",
                "ផ្នែក G",
                "2162",
                "រឺម៉ក 4A-1617",
                "រឺម៉ក 4A-1686",
                "រឺម៉ក 4A-1611",
                "យានដ្ឋាន",
                "5 Trucks",
                "0022",
                "4631",
                "រឺម៉ក 4A-3125",
                "រឺម៉ក 4A-2435",
                "5798",
                "1488",
                "រឺម៉ក 4A-8216",
                "រឺម៉ក 4A-1695",
                "រឺម៉ក 4A-1694",
                "ជាងណុយ",
                "0589",
                "3652",
                "0937",
                "5423",
                "ជាងធុន",
                "5799",
                "8395",
                "ជាងនីន"
        ));
    }
}
