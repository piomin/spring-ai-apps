package pl.piomin.services.travel.search;

public interface HotelSearch {

    HotelOffer best(String city, String startDate, String endDate);

}
