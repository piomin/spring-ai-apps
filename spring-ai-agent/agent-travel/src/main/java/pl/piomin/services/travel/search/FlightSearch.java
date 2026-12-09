package pl.piomin.services.travel.search;

public interface FlightSearch {

    FlightOffer cheapest(String from, String to, String startDate, String endDate);

}
