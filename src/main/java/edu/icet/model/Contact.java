package edu.icet.model;

import java.io.Serializable;

public record Contact(int id, String name, String phone, String email, String address) implements Serializable {
    @Override
    public String toString() {
        return name;
    }
}
