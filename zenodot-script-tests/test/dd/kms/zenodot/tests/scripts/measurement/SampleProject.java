package dd.kms.zenodot.tests.scripts.measurement;

import java.time.LocalDateTime;

/**
 * Creates the project that the scripts of the tests get. The data are simple and the same in each run.
 */
public final class SampleProject
{
	public static Project create() {
		Project project = new Project("Test drive");

		Group vehicle = project.createGroup("Vehicle", LocalDateTime.of(2026, 5, 4, 9, 30));
		addProperties(vehicle.createChannel("Speed", Unit.KILOMETER_PER_HOUR, 2,
			0, 0, 8, 17, 26, 34, 41, 47, 50, 50, 49, 50, 51, 50, 42, 31, 19, 8, 0, 0), "GPS", 7, true);
		addProperties(vehicle.createChannel("Wheel speed", Unit.METER_PER_SECOND, 2,
			0, 0, 2.5, 4.5, 7.5, 9.5, 11.5, 13, 14, 14, 13.5, 14, 14, 14, 11.5, 8.5, 5.5, 2, 0, 0), "Encoder", 3, true);
		addProperties(vehicle.createChannel("Battery", Unit.VOLT, 1,
			12.5, 12.25, 13.75, 14, 14, 14.25, 14, 14, 13.75, 12.5), "Voltmeter", 1, false);

		Group engine = project.createGroup("Engine", LocalDateTime.of(2026, 5, 4, 9, 30, 5));
		addProperties(engine.createChannel("Engine speed", Unit.REVOLUTIONS_PER_MINUTE, 2,
			800, 810, 1500, 2200, 2900, 2100, 2600, 3000, 2000, 2000, 1950, 2000, 2050, 2000, 1600, 1300, 1000, 850, 800, 800), "Hall", 12, true);
		addProperties(engine.createChannel("Oil temperature", Unit.CELSIUS, 1,
			20, 24, 31, 40, 52, 63, 72, 79, 84, 87), "PT100", 4, true);
		addProperties(engine.createChannel("Coolant temperature", Unit.KELVIN, 1,
			293.15, 299.15, 308.15, 320.15, 333.15, 343.15, 351.15, 357.15, 361.15, 363.15), "PT100", 5, false);
		addProperties(engine.createChannel("Oil pressure", Unit.BAR, 2,
			0, 1.5, 2.5, 3, 3.5, 3, 3.25, 3.5, 3, 3, 0.25, 3, 3, 3, 2.5, 2.25, 2, 1.5, 1.5, 1.5), "Piezo", 9, true);

		project.createGroup("Empty recording", LocalDateTime.of(2026, 5, 4, 11, 0));
		return project;
	}

	private static void addProperties(Channel channel, String sensor, int input, boolean isCalibrated) {
		channel.getProperties().put("sensor", sensor);
		channel.getProperties().put("input", input);
		channel.getProperties().put("calibrated", isCalibrated);
	}
}
