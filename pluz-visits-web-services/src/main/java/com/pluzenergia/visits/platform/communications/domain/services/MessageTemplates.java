package com.pluzenergia.visits.platform.communications.domain.services;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Texts of the WhatsApp messages, written the way the customer reads them (Peruvian Spanish). */
public final class MessageTemplates {

    private static final Locale ES_PE = Locale.forLanguageTag("es-PE");

    private MessageTemplates() { }

    /** 9:00 -> "9:00 a. m.", 14:30 -> "2:30 p. m.", 12:00 -> "12:00 p. m." */
    public static String time(LocalTime time) {
        int hour = time.getHour() % 12 == 0 ? 12 : time.getHour() % 12;
        return String.format("%d:%02d %s", hour, time.getMinute(), time.getHour() < 12 ? "a. m." : "p. m.");
    }

    public static String window(LocalTime start, LocalTime end) {
        return time(start) + " a " + time(end);
    }

    /** "miércoles 25 de noviembre" */
    public static String longDate(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, ES_PE) + " " + date.getDayOfMonth() + " de "
                + date.getMonth().getDisplayName(TextStyle.FULL, ES_PE);
    }

    public static String languages(List<String> labels) {
        var lower = labels.stream().map(l -> l.toLowerCase(ES_PE)).toList();
        if (lower.size() <= 1) return String.join("", lower);
        return lower.subList(0, lower.size() - 1).stream().collect(Collectors.joining(", ")) + " y " + lower.getLast();
    }

    public static String technicianAssigned(String date, String window, String technician, String languages) {
        var when = capitalize(date) + ", de " + window;
        // The window may already end with a period ("11:00 a. m."): do not write "a. m.."
        return "Tu visita fue asignada. " + (when.endsWith(".") ? when + " " : when + ". ") + "Te atenderá " + technician
                + ", técnico de Pluz, que habla " + languages + ".";
    }

    public static String rescheduled(String firstName, String date, String window) {
        return "Listo, " + firstName + ", tu visita quedó reprogramada para el " + date + ", de " + window + ".";
    }

    public static String cancelled(String firstName) {
        return "Hola " + firstName + ", tu visita de factibilidad fue cancelada. Si necesitas una nueva fecha, escríbenos.";
    }

    public static String onTheWay(String technician, int etaMinutes, String code) {
        return technician + " viene en camino. Llegamos en unos " + etaMinutes + " minutos. Tu código de visita es "
                + code + ". Dale este código al técnico cuando llegue.";
    }

    public static String visitStarted() {
        return "Confirmamos tu código. Tu visita está en curso.";
    }

    public static String attended(String firstName) {
        return "Tu visita quedó atendida. Gracias, " + firstName + ".";
    }

    public static String absent() {
        return "No pudimos atenderte hoy. Te escribiremos para reprogramar tu visita.";
    }

    public static String technicianCannotFindHouse(String technician) {
        return technician + " no encuentra tu casa. ¿Puedes darnos una referencia o compartir tu ubicación?";
    }

    public static String technicianDelayed(String technician, int minutes) {
        return technician + " se demorará unos " + minutes + " minutos más. Gracias por tu paciencia.";
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
