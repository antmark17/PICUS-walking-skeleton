package it.picus.territory.infrastructure;

import jakarta.persistence.*;

@Entity
@Table(name = "territory_borders")
public class BorderEntity {
    @Id @Column(length = 65) private String id;
    @Column(name = "first_code", nullable = false, length = 32) private String firstCode;
    @Column(name = "second_code", nullable = false, length = 32) private String secondCode;
    protected BorderEntity() {}
    BorderEntity(String first, String second) {
        firstCode = first.compareTo(second) < 0 ? first : second;
        secondCode = first.compareTo(second) < 0 ? second : first;
        id = key(first, second);
    }
    static String key(String first, String second) {
        return first.compareTo(second) < 0 ? first + "|" + second : second + "|" + first;
    }
    String other(String code) { return firstCode.equals(code) ? secondCode : firstCode; }
}
