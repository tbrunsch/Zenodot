package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.tagfiles.AllowList;
import dd.kms.zenodot.v2.tagfiles.ApiDescription;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ApiDescriptionTest
{
	private static final AllowList	ALLOW_LIST	= AllowList.forTag("allowed");

	@Test
	public void testDescription() throws Exception {
		assertDescription(String.join("\n",
			"@tag write -> allowed: Changes channels",
			"@tag read -> allowed: Reads channels",
			"@tag deleting: Deletes channels",
			"C#rename(*) write",
			"C#delete()  deleting",
			"C.State#name() allowed",
			"C#getName() read",
			"C#getId() read, basic",
			"C#compareTo(java.lang.Object) allowed",
			"C#index read",
			"C#unit write",
			"C allowed"),
			"Tags:",
			"  read: Reads channels",
			"  write: Changes channels",
			"",
			"class C",
			"  final int index  // read",
			"  String unit  // write",
			"  int compareTo(C)",
			"  int getId()  // basic, read",
			"  String getName()  // read",
			"  void rename(String)  // write",
			"  void rename(String, int)  // write",
			"",
			"enum C.State",
			"  String name()",
			"");
	}

	@Test
	public void testAllMembers() throws Exception {
		assertDescription("C#* allowed\nC#delete() deleting",
			"class C",
			"  Channel()",
			"  Channel(String)",
			"  static final int MAX_LENGTH",
			"  int id",
			"  final int index",
			"  static int numChannels",
			"  String unit",
			"  int compareTo(C)",
			"  static C create(String)",
			"  void delete()  // deleting",
			"  String format(String, Object...)",
			"  int[] getData()",
			"  int getId()",
			"  String getName()",
			"  C.State getState()",
			"  double getValue(int[], double[][])",
			"  <T extends Number> java.util.List<T> getValues(Class<? extends T>, java.util.List<? super Integer>)",
			"  void rename(String)",
			"  void rename(String, int)",
			"");
	}

	@Test
	public void testInheritedGenericMethods() throws Exception {
		assertDescription("C.ChannelList#get(int) allowed\nC.ChannelList#addAll(java.util.Collection) allowed\nC.ChannelList#toString() allowed\njava.util.List#get(int) allowed\njava.util.List#containsAll(*) allowed",
			"class C.ChannelList",
			"  boolean addAll(java.util.Collection<? extends C>)",
			"  C get(int)",
			"  String toString()",
			"",
			"interface java.util.List<E>",
			"  boolean containsAll(java.util.Collection<?>)",
			"  E get(int)",
			"");
	}

	/**
	 * The order of the files and entries does not matter
	 */
	@Test
	public void testSeveralFiles() throws Exception {
		JavaTagFile entries = JavaTagFileTest.load("C#getName() read\njava.lang.Comparable#compareTo(*) read");
		JavaTagFile relations = JavaTagFileTest.load("@tag read -> allowed\nC#getId() read");
		assertEquals("", ApiDescription.create(ALLOW_LIST, entries));
		String description = ApiDescription.create(ALLOW_LIST, entries, relations);
		assertEquals(description, ApiDescription.create(ALLOW_LIST, relations, entries));
		assertTrue(description.endsWith("  String getName()  // read\n\ninterface Comparable<T>\n  int compareTo(T)  // read\n"), description);
	}

	/**
	 * With {@code *}, they would only distract from the members of the class
	 */
	@Test
	public void testObjectMethodsAreOmitted() throws Exception {
		assertFalse(create("java.util.List#* allowed").contains("notifyAll"));
		assertTrue(create("java.lang.Object#* allowed").contains("  void notifyAll()"));
	}

	private static void assertDescription(String file, String... expectedLines) throws TagFileException {
		assertEquals(String.join("\n", expectedLines), create(file).replace(Channel.class.getName(), "C"));
	}

	private static String create(String file) throws TagFileException {
		return ApiDescription.create(ALLOW_LIST, JavaTagFileTest.load(file));
	}
}
